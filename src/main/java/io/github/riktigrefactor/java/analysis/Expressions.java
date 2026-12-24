package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import javax.lang.model.element.Element;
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

    /** Whether the expression is a compile-time constant expression (JLS 15.29). */
    public static boolean isConstant(Compilation compilation, TreePath path) {
        Tree tree = path.getLeaf();
        return switch (tree) {
            case LiteralTree literal -> literal.getKind() != Tree.Kind.NULL_LITERAL;
            case ParenthesizedTree t -> isConstant(compilation, new TreePath(path, t.getExpression()));
            case UnaryTree t ->
                switch (t.getKind()) {
                    case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> false;
                    default -> isConstant(compilation, new TreePath(path, t.getExpression()));
                };
            case BinaryTree t ->
                isConstant(compilation, new TreePath(path, t.getLeftOperand()))
                        && isConstant(compilation, new TreePath(path, t.getRightOperand()));
            case ConditionalExpressionTree t ->
                isConstant(compilation, new TreePath(path, t.getCondition()))
                        && isConstant(compilation, new TreePath(path, t.getTrueExpression()))
                        && isConstant(compilation, new TreePath(path, t.getFalseExpression()));
            case TypeCastTree t -> isConstant(compilation, new TreePath(path, t.getExpression()));
            case IdentifierTree t -> isConstantVariable(compilation, path);
            case MemberSelectTree t -> isConstantVariable(compilation, path);
            default -> false;
        };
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
