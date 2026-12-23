package io.github.riktigrefactor.java.extraction;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import io.github.riktigrefactor.java.analysis.Compilation;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;

/**
 * A selection of statements that returns from its function and ends the function's body, so a new function can hold it
 * and the old one can return what the new one returns. The function is a method, a constructor or a lambda.
 *
 * @param returnType what the function returns, {@code void} for a constructor; null when a lambda's can't be told
 */
public record TailReturn(TypeMirror returnType) {

    public boolean returnsAValue() {
        return returnType.getKind() != TypeKind.VOID;
    }

    /** Null when the selection has no {@code return} of its function, or does not end the function's body. */
    public static TailReturn of(Compilation compilation, Selection selection) {
        if (selection.isExpression() || !hasOwnReturn(selection)) {
            return null;
        }
        TreePath body = selection.statements().getFirst().getParentPath();
        if (!(body.getLeaf() instanceof BlockTree block)
                || block.getStatements().getLast()
                        != selection.statements().getLast().getLeaf()) {
            return null;
        }
        TreePath function = body.getParentPath();
        return switch (function.getLeaf()) {
            case MethodTree method -> new TailReturn(returnTypeOfMethod(compilation, function));
            case LambdaExpressionTree lambda -> new TailReturn(returnTypeOfLambda(compilation, function));
            default -> null;
        };
    }

    /** Whether a {@code return} in the selection leaves the function around it, not a lambda or class inside it. */
    private static boolean hasOwnReturn(Selection selection) {
        boolean[] found = new boolean[1];
        for (TreePath root : selection.roots()) {
            new TreeScanner<Void, Void>() {
                @Override
                public Void visitClass(ClassTree tree, Void unused) {
                    return null;
                }

                @Override
                public Void visitLambdaExpression(LambdaExpressionTree tree, Void unused) {
                    return null;
                }

                @Override
                public Void visitReturn(ReturnTree tree, Void unused) {
                    found[0] = true;
                    return null;
                }
            }.scan(root.getLeaf(), null);
        }
        return found[0];
    }

    private static TypeMirror returnTypeOfMethod(Compilation compilation, TreePath method) {
        ExecutableElement element = (ExecutableElement) compilation.trees.getElement(method);
        return element.getKind() == ElementKind.CONSTRUCTOR
                ? compilation.types.getNoType(TypeKind.VOID)
                : element.getReturnType();
    }

    /**
     * The return type of the method the lambda implements, as a member of the lambda's target type. Null for an
     * intersection target, for a wildcard, and when the interface inherits abstract methods that return different
     * types.
     */
    private static TypeMirror returnTypeOfLambda(Compilation compilation, TreePath lambda) {
        if (!(compilation.trees.getTypeMirror(lambda) instanceof DeclaredType target)) {
            return null;
        }
        List<TypeMirror> returnTypes = new ArrayList<>();
        TypeElement targetInterface = (TypeElement) target.asElement();
        for (Element member : compilation.elements.getAllMembers(targetInterface)) {
            if (member instanceof ExecutableElement method
                    && method.getModifiers().contains(Modifier.ABSTRACT)
                    && !isMethodOfObject(compilation, method)) {
                ExecutableType asMember = (ExecutableType) compilation.types.asMemberOf(target, method);
                returnTypes.add(asMember.getReturnType());
            }
        }
        if (returnTypes.isEmpty()
                || returnTypes.getFirst().getKind() == TypeKind.WILDCARD
                || !returnTypes.stream()
                        .allMatch(type ->
                                type.toString().equals(returnTypes.getFirst().toString()))) {
            return null;
        }
        return returnTypes.getFirst();
    }

    private static boolean isMethodOfObject(Compilation compilation, ExecutableElement method) {
        TypeElement object = compilation.elements.getTypeElement("java.lang.Object");
        TypeElement declaring = (TypeElement) method.getEnclosingElement();
        return object.getEnclosedElements().stream()
                .anyMatch(member -> member instanceof ExecutableElement ofObject
                        && ofObject.getModifiers().contains(Modifier.PUBLIC)
                        && compilation.elements.overrides(method, ofObject, declaring));
    }
}
