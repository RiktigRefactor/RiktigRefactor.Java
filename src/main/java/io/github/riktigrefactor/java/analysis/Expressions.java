package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;

/** Helpers about expressions shared by several refactorings. */
public final class Expressions {
    private Expressions() {}

    /** The innermost expression whose text, trimmed of whitespace, is exactly [start, end), or null. */
    public static TreePath find(Compilation compilation, String file, int rawStart, int rawEnd) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = compilation.sources.get(file);
        if (unit == null || rawStart < 0 || rawEnd > text.length() || rawStart >= rawEnd) {
            return null;
        }
        int start = rawStart;
        int end = rawEnd;
        while (start < end && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        int selectionStart = start;
        int selectionEnd = end;
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree == null) {
                    return null;
                }
                long s = compilation.start(unit, tree);
                long e = compilation.end(unit, tree);
                if (s > selectionStart || e < selectionEnd) {
                    return null;
                }
                if (s == selectionStart && e == selectionEnd && tree instanceof ExpressionTree) {
                    found[0] = new TreePath(getCurrentPath(), tree);
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        return found[0];
    }

    /**
     * Whether the expression is a call or field of a generic member, whose erased type is wider than the expression's.
     * The compiler casts its value only as far as the code around it needs; a variable, parameter or return type of the
     * expression's type casts it fully, which throws when the value is not of that type (heap pollution).
     */
    public static boolean wouldBeCastToItsType(Compilation compilation, TreePath expression) {
        TreePath path = expression;
        while (path.getLeaf() instanceof ParenthesizedTree parenthesized) {
            path = new TreePath(path, parenthesized.getExpression());
        }
        Element element = compilation.trees.getElement(path);
        TypeMirror declared;
        if (path.getLeaf() instanceof MethodInvocationTree && element instanceof ExecutableElement method) {
            declared = method.getReturnType();
        } else if (element != null && element.getKind() == ElementKind.FIELD) {
            declared = element.asType();
        } else {
            return false;
        }
        TypeMirror type = compilation.trees.getTypeMirror(expression);
        return type.getKind() != TypeKind.VOID
                && !compilation.types.isSubtype(compilation.types.erasure(declared), compilation.types.erasure(type));
    }

    /** Whether the expression is a compile-time constant expression (JLS 15.29). */
    public static boolean isConstant(Compilation compilation, TreePath path) {
        return isConstant(compilation, path, null);
    }

    /** Whether the expression would be constant if {@code assumedConstant} were a constant variable. */
    private static boolean isConstant(Compilation compilation, TreePath path, VariableElement assumedConstant) {
        Tree tree = path.getLeaf();
        return switch (tree) {
            case LiteralTree literal -> literal.getKind() != Tree.Kind.NULL_LITERAL;
            case ParenthesizedTree t -> isConstant(compilation, new TreePath(path, t.getExpression()), assumedConstant);
            case UnaryTree t ->
                switch (t.getKind()) {
                    case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> false;
                    default -> isConstant(compilation, new TreePath(path, t.getExpression()), assumedConstant);
                };
            case BinaryTree t ->
                isConstant(compilation, new TreePath(path, t.getLeftOperand()), assumedConstant)
                        && isConstant(compilation, new TreePath(path, t.getRightOperand()), assumedConstant);
            case ConditionalExpressionTree t ->
                isConstant(compilation, new TreePath(path, t.getCondition()), assumedConstant)
                        && isConstant(compilation, new TreePath(path, t.getTrueExpression()), assumedConstant)
                        && isConstant(compilation, new TreePath(path, t.getFalseExpression()), assumedConstant);
            case TypeCastTree t -> isConstant(compilation, new TreePath(path, t.getExpression()), assumedConstant);
            case IdentifierTree t ->
                isConstantVariable(compilation, path)
                        || (assumedConstant != null && assumedConstant.equals(compilation.trees.getElement(path)));
            case MemberSelectTree t -> isConstantVariable(compilation, path);
            default -> false;
        };
    }

    /**
     * Whether putting a constant expression in the place of {@code use}, which is not constant, can be observed: a
     * string that was computed becomes an interned literal, or a final variable becomes a constant variable, whose uses
     * can then convert and compare differently. {@code variable} is what {@code use} names, when all its uses are
     * replaced, or null.
     */
    public static boolean wouldFormAConstant(Compilation compilation, TreePath use, VariableElement variable) {
        TreePath constant = use;
        boolean isLargerThanUse = false;
        while (isConstantWithOperand(compilation, constant.getParentPath(), constant.getLeaf(), variable)) {
            constant = constant.getParentPath();
            isLargerThanUse |= !(constant.getLeaf() instanceof ParenthesizedTree);
        }
        Tree parent = constant.getParentPath().getLeaf();
        if (parent instanceof VariableTree declaration
                && declaration.getInitializer() == constant.getLeaf()
                && declaration.getModifiers().getFlags().contains(Modifier.FINAL)) {
            return true;
        }
        boolean isInConcatenation = parent.getKind() == Tree.Kind.PLUS;
        TypeMirror type = compilation.trees.getTypeMirror(constant);
        return isLargerThanUse && !isInConcatenation && !type.getKind().isPrimitive();
    }

    /** Whether the parent is an operator whose operands are all constant, taking {@code operand} to be constant. */
    private static boolean isConstantWithOperand(
            Compilation compilation, TreePath parent, Tree operand, VariableElement variable) {
        List<ExpressionTree> operands = switch (parent.getLeaf()) {
            case ParenthesizedTree t -> List.of(t.getExpression());
            case TypeCastTree t -> List.of(t.getExpression());
            case UnaryTree t -> List.of(t.getExpression());
            case BinaryTree t -> List.of(t.getLeftOperand(), t.getRightOperand());
            case ConditionalExpressionTree t ->
                List.of(t.getCondition(), t.getTrueExpression(), t.getFalseExpression());
            default -> null;
        };
        return operands != null
                && operands.stream()
                        .allMatch(o -> o == operand || isConstant(compilation, new TreePath(parent, o), variable));
    }

    /** Whether a final variable of the type is a constant variable when its initializer is constant (JLS 4.12.4). */
    public static boolean canBeConstant(TypeMirror type) {
        return type.getKind().isPrimitive()
                || (type instanceof DeclaredType declared
                        && ((TypeElement) declared.asElement())
                                .getQualifiedName()
                                .contentEquals("java.lang.String"));
    }

    private static boolean isConstantVariable(Compilation compilation, TreePath path) {
        Element element = compilation.trees.getElement(path);
        return element instanceof VariableElement variable && variable.getConstantValue() != null;
    }

    /** The source spelling of a type, or null when it can't be written (capture, anonymous, intersection...). */
    public static String writableType(TypeMirror type) {
        if (type == null) {
            return null;
        }
        TypeKind kind = type.getKind();
        if (!(kind.isPrimitive() || kind == TypeKind.DECLARED || kind == TypeKind.ARRAY || kind == TypeKind.TYPEVAR)) {
            return null;
        }
        String text = type.toString();
        if (text.contains("capture")
                || text.contains("<anonymous")
                || text.contains("&")
                || text.contains("<none>")
                || text.contains("<nulltype>")) {
            return null;
        }
        return text;
    }
}
