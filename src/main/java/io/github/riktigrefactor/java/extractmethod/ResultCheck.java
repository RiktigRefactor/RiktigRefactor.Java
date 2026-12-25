package io.github.riktigrefactor.java.extractmethod;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Meaning;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.analysis.Verification;
import io.github.riktigrefactor.java.extraction.Selection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/**
 * What the re-binding check cannot see in the result of Extract Method, because the trees are new: the call reaches the
 * new method and nothing else does, the new method's types are the ones the selection had, and the moved expression
 * still calls what it called.
 */
final class ResultCheck {
    private final Compilation original;
    private final Verification verification;
    private final Compilation result;
    private final String file;
    private final Selection selection;
    private final String newName;
    private final String resultRecordName;
    private final CompilationUnitTree resultUnit;

    ResultCheck(
            Compilation original,
            Verification verification,
            String file,
            Selection selection,
            String newName,
            String resultRecordName) {
        this.original = original;
        this.verification = verification;
        this.result = verification.edited;
        this.file = file;
        this.selection = selection;
        this.newName = newName;
        this.resultRecordName = resultRecordName;
        this.resultUnit = result.unitsByFile.get(file);
    }

    /**
     * What the new declarations were written to be; {@code returnType} is null when the method returns the new record,
     * and {@code resultRecordComponents} is null when there is no record.
     */
    record Intended(
            List<VariableElement> inputs,
            TypeMirror returnType,
            List<TypeMirror> exceptions,
            List<TypeVariable> ownTypeVariables,
            List<VariableElement> resultRecordComponents) {
        boolean hasResultRecord() {
            return resultRecordComponents != null;
        }
    }

    /** Null when the result is as intended; otherwise what is wrong with it. */
    String problem(int callStart, int movedCodeStart, int movedCodeLength, Intended intended) {
        List<VariableElement> inputs = intended.inputs();
        boolean hasResultRecord = intended.hasResultRecord();
        if (timesWritten(newName) != 2) {
            return "The name '" + newName + "' is written somewhere other than the new method and its call.";
        }
        if (hasResultRecord && timesWritten(resultRecordName) != 3) {
            return "The name '" + resultRecordName + "' is written somewhere other than the new record and its uses.";
        }
        List<TreePath> declarations = new ArrayList<>();
        List<TreePath> calls = new ArrayList<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree tree, Void unused) {
                if (tree.getName().contentEquals(newName)) {
                    declarations.add(getCurrentPath());
                }
                return super.visitMethod(tree, unused);
            }

            @Override
            public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
                if (result.start(resultUnit, tree) == callStart) {
                    calls.add(getCurrentPath());
                }
                return super.visitMethodInvocation(tree, unused);
            }
        }.scan(new TreePath(resultUnit), null);
        if (declarations.size() != 1 || calls.isEmpty()) {
            return "The new method or its call can't be found in the result.";
        }
        if (!(result.trees.getElement(declarations.getFirst()) instanceof ExecutableElement method)
                || !method.getModifiers().contains(Modifier.PRIVATE)) {
            return "The new method is not a private method.";
        }
        // Calls that start at the same place are the receiver chain of one another.
        TreePath call = calls.stream()
                .filter(each -> method.equals(result.trees.getElement(each)))
                .findFirst()
                .orElse(null);
        if (call == null) {
            return "The call does not reach the new method.";
        }
        if (method.getParameters().size() != inputs.size()) {
            return "The new method does not have one parameter for each input.";
        }
        for (int i = 0; i < inputs.size(); i++) {
            String before = identity(original, inputs.get(i).asType());
            String after = identity(result, method.getParameters().get(i).asType());
            if (!before.equals(after)) {
                return "The parameter '" + inputs.get(i).getSimpleName() + "' has the type " + shown(after)
                        + " instead of " + shown(before) + ".";
            }
        }
        if (intended.returnType() != null
                && !identity(original, intended.returnType()).equals(identity(result, method.getReturnType()))) {
            return "The new method returns " + method.getReturnType() + " instead of " + intended.returnType() + ".";
        }
        String problem = problemWithOtherTypes(method, intended);
        if (problem != null) {
            return problem;
        }
        if (selection.isExpression()) {
            TypeMirror typeBefore = original.trees.getTypeMirror(selection.expression());
            String before = identity(original, typeBefore);
            String after = identity(result, result.trees.getTypeMirror(call));
            String declared = identity(result, method.getReturnType());
            if (!before.equals(after) || !before.equals(declared)) {
                return "The call has the type " + shown(after) + " instead of " + shown(before) + ".";
            }
            if (selection.expression().getLeaf().getKind() == Tree.Kind.METHOD_INVOCATION) {
                return problemWithMovedCall(movedCodeStart, movedCodeLength);
            }
        }
        return null;
    }

    /** Compares the types the re-binding check does not reach: the throws clause, the bounds, and the record. */
    private String problemWithOtherTypes(ExecutableElement method, Intended intended) {
        if (!identities(original, intended.exceptions()).equals(identities(result, method.getThrownTypes()))) {
            return "The throws clause names other classes than the selection throws.";
        }
        if (method.getTypeParameters().size() != intended.ownTypeVariables().size()) {
            return "The new method does not have the intended type parameters.";
        }
        for (int i = 0; i < intended.ownTypeVariables().size(); i++) {
            TypeParameterElement before =
                    (TypeParameterElement) intended.ownTypeVariables().get(i).asElement();
            TypeParameterElement after = method.getTypeParameters().get(i);
            if (!before.getSimpleName().contentEquals(after.getSimpleName())
                    || !identities(original, before.getBounds()).equals(identities(result, after.getBounds()))) {
                return "The type parameter '" + before.getSimpleName() + "' does not have the bounds it had.";
            }
        }
        if (intended.hasResultRecord()) {
            TypeElement record = null;
            for (Element member : method.getEnclosingElement().getEnclosedElements()) {
                if (member instanceof TypeElement type && type.getSimpleName().contentEquals(resultRecordName)) {
                    record = type;
                }
            }
            if (record == null) {
                return "The new record can't be found in the result.";
            }
            if (!result.types.isSameType(
                    result.types.erasure(method.getReturnType()), result.types.erasure(record.asType()))) {
                return "The new method does not return the new record.";
            }
            List<TypeMirror> componentsBefore = intended.resultRecordComponents().stream()
                    .map(VariableElement::asType)
                    .toList();
            List<TypeMirror> componentsAfter = new ArrayList<>();
            record.getRecordComponents().forEach(c -> componentsAfter.add(c.asType()));
            if (!identities(original, componentsBefore).equals(identities(result, componentsAfter))) {
                return "The components of the new record do not have the types of the written variables.";
            }
        }
        return null;
    }

    private static List<String> identities(Compilation compilation, List<? extends TypeMirror> types) {
        return types.stream().map(t -> identity(compilation, t)).toList();
    }

    /**
     * A selected call and the call that replaces it have the same extent and kind, so the re-binding check can't tell
     * them apart and skips them; this compares the moved call directly.
     */
    private String problemWithMovedCall(int movedCodeStart, int movedCodeLength) {
        TreePath[] moved = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
                if (result.start(resultUnit, tree) == movedCodeStart
                        && result.end(resultUnit, tree) == movedCodeStart + movedCodeLength) {
                    moved[0] = getCurrentPath();
                }
                return super.visitMethodInvocation(tree, unused);
            }
        }.scan(new TreePath(resultUnit), null);
        if (moved[0] == null) {
            return "The moved call can't be found in the new method.";
        }
        Element before = original.trees.getElement(selection.expression());
        Element after = result.trees.getElement(moved[0]);
        if (before == null || after == null) {
            return "The moved call does not resolve to a method.";
        }
        String keyBefore = Bindings.of(original, Map.of()).elementKey(before);
        String keyAfter = Bindings.of(result, verification.editsByFile).elementKey(after);
        if (!keyBefore.equals(keyAfter)) {
            return "The moved call would reach " + Meaning.words(keyAfter, original.sources) + " instead of "
                    + Meaning.words(keyBefore, original.sources) + ".";
        }
        String typeBefore = identity(original, original.trees.getTypeMirror(selection.expression()));
        TypeMirror movedType = result.trees.getTypeMirror(moved[0]);
        if (movedType.toString().contains("capture#")) {
            // Where the call stood, its type was inferred to fit; after `return`, it can be a captured wildcard, which
            // differs from that only for the compiler when both have one erasure.
            typeBefore =
                    identity(original, original.types.erasure(original.trees.getTypeMirror(selection.expression())));
            movedType = result.types.erasure(movedType);
        }
        String typeAfter = identity(result, movedType);
        if (!typeBefore.equals(typeAfter)) {
            return "The moved call has the type " + shown(typeAfter) + " instead of " + shown(typeBefore) + ".";
        }
        return null;
    }

    private int timesWritten(String name) {
        int count = 0;
        for (Token token : result.tokensByFile.get(file)) {
            if (token.isIdentifier(name)) {
                count++;
            }
        }
        return count;
    }

    /** The type as written, with the binary name of every class it mentions, so that two classes of one name differ. */
    private static String identity(Compilation compilation, TypeMirror type) {
        StringBuilder identity = new StringBuilder(String.valueOf(type));
        appendClasses(compilation, type, identity);
        return identity.toString();
    }

    /** The type of an {@link #identity}, without the names of its classes. */
    private static String shown(String identity) {
        return identity.split(" \\| ", 2)[0];
    }

    private static void appendClasses(Compilation compilation, TypeMirror type, StringBuilder identity) {
        switch (type) {
            case null -> {}
            case ArrayType array -> appendClasses(compilation, array.getComponentType(), identity);
            case DeclaredType declared -> {
                identity.append(" | ").append(compilation.elements.getBinaryName((TypeElement) declared.asElement()));
                declared.getTypeArguments().forEach(a -> appendClasses(compilation, a, identity));
                if (declared.getEnclosingType().getKind() != TypeKind.NONE) {
                    appendClasses(compilation, declared.getEnclosingType(), identity);
                }
            }
            case WildcardType wildcard -> {
                appendClasses(compilation, wildcard.getExtendsBound(), identity);
                appendClasses(compilation, wildcard.getSuperBound(), identity);
            }
            default -> {}
        }
    }
}
