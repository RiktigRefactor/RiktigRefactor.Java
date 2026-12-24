package io.github.riktigrefactor.java.removedeadassignment;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.VariableElement;

/**
 * Deletes an assignment {@code x = value;} (or the declaration {@code T x = value;}) of a local variable that nothing in
 * the file ever reads, when evaluating the value has no effect and cannot throw. The cursor is on the statement.
 */
public final class RemoveDeadAssignment {
    private RemoveDeadAssignment() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive Remove Dead Assignment: deletes the statement with no checks. */
    public static Outcome runNaive(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, true);
    }

    private static Outcome run(Map<String, String> sources, String file, int cursor, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = sources.get(file);
        Support support = new Support(compilation);
        TreePath statement = statementAt(compilation, unit, cursor);
        if (statement == null) {
            return Outcome.refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The cursor is not on an assignment statement.",
                    file,
                    cursor,
                    cursor);
        }
        VariableElement variable;
        TreePath value;
        boolean isDeclaration = statement.getLeaf() instanceof VariableTree;
        if (statement.getLeaf() instanceof VariableTree declaration && declaration.getInitializer() != null) {
            variable = compilation.trees.getElement(statement) instanceof VariableElement v ? v : null;
            value = new TreePath(statement, declaration.getInitializer());
        } else if (statement.getLeaf() instanceof ExpressionStatementTree expression
                && expression.getExpression() instanceof AssignmentTree assignment
                && assignment.getVariable() instanceof IdentifierTree target) {
            TreePath assignmentPath = new TreePath(statement, assignment);
            variable = compilation.trees.getElement(new TreePath(assignmentPath, target)) instanceof VariableElement v
                    ? v
                    : null;
            value = new TreePath(assignmentPath, assignment.getExpression());
        } else {
            return Outcome.refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The cursor is not on an assignment statement.",
                    file,
                    cursor,
                    cursor);
        }
        if (variable == null || variable.getKind() != ElementKind.LOCAL_VARIABLE) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL, "The assigned name is not a local variable.", file, cursor, cursor);
        }
        Tree container = statement.getParentPath().getLeaf();
        if (!(container instanceof BlockTree) && !(container instanceof CaseTree)) {
            return Outcome.refuse(
                    RefusalCodes.NO_STATEMENT_CONTEXT,
                    "The statement is not directly in a block.",
                    file,
                    cursor,
                    cursor);
        }
        if (!naive) {
            int[] counts = new int[2];
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitIdentifier(IdentifierTree node, Void unused) {
                    if (variable.equals(compilation.trees.getElement(getCurrentPath()))) {
                        boolean plainWrite = Support.isWrite(getCurrentPath())
                                && getCurrentPath().getParentPath().getLeaf() instanceof AssignmentTree;
                        counts[plainWrite ? 0 : 1]++;
                    }
                    return null;
                }
            }.scan(new TreePath(unit), null);
            if (counts[1] > 0) {
                return Outcome.refuse(
                        RefusalCodes.VARIABLE_IS_READ,
                        "The variable is read somewhere, so the assignment may not be dead.",
                        file,
                        cursor,
                        cursor);
            }
            if (isDeclaration && counts[0] > 0) {
                return Outcome.refuse(
                        RefusalCodes.VARIABLE_IS_READ,
                        "The variable is assigned elsewhere, so its declaration can't be deleted.",
                        file,
                        cursor,
                        cursor);
            }
            boolean isUnboxed = variable.asType().getKind().isPrimitive()
                    && !compilation.trees.getTypeMirror(value).getKind().isPrimitive();
            if (isUnboxed || !isPure(compilation, support, value)) {
                return Outcome.refuse(
                        RefusalCodes.EVALUATION_ORDER,
                        "The assigned value may have an effect or throw, so deleting it could be observed.",
                        file,
                        cursor,
                        cursor);
            }
        }
        int start = (int) compilation.start(unit, statement.getLeaf());
        int end = (int) compilation.end(unit, statement.getLeaf());
        int lineStart = text.lastIndexOf('\n', start - 1) + 1;
        int lineEnd = text.indexOf('\n', end);
        if (lineEnd >= 0
                && text.substring(lineStart, start).isBlank()
                && text.substring(end, lineEnd).isBlank()) {
            if (!naive
                    && (text.substring(start, end).contains("//")
                            || text.substring(start, end).contains("/*"))) {
                return Outcome.refuse(
                        RefusalCodes.COMMENT_WOULD_BE_LOST,
                        "A comment in the statement would be deleted.",
                        file,
                        start,
                        end);
            }
            start = lineStart;
            end = lineEnd + 1;
        }
        List<TextEdit> edits = List.of(new TextEdit(file, start, end, ""));
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                Bindings.Binding::binding);
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return new Outcome.Success(edits, List.of());
    }

    /** Evaluating it has no effect and cannot throw: literals and locals joined by operators that cannot throw. */
    private static boolean isPure(Compilation compilation, Support support, TreePath path) {
        Tree tree = path.getLeaf();
        return switch (tree) {
            case LiteralTree t -> true;
            case ParenthesizedTree t -> isPure(compilation, support, new TreePath(path, t.getExpression()));
            case UnaryTree t ->
                switch (t.getKind()) {
                    case UNARY_MINUS, UNARY_PLUS, LOGICAL_COMPLEMENT, BITWISE_COMPLEMENT ->
                        primitiveOrString(compilation, new TreePath(path, t.getExpression()))
                                && isPure(compilation, support, new TreePath(path, t.getExpression()));
                    default -> false;
                };
            case BinaryTree t ->
                switch (t.getKind()) {
                    case DIVIDE, REMAINDER -> false;
                    default ->
                        primitiveOrString(compilation, new TreePath(path, t.getLeftOperand()))
                                && primitiveOrString(compilation, new TreePath(path, t.getRightOperand()))
                                && isPure(compilation, support, new TreePath(path, t.getLeftOperand()))
                                && isPure(compilation, support, new TreePath(path, t.getRightOperand()));
                };
            case IdentifierTree t -> support.isSideEffectFree(path);
            default -> false;
        };
    }

    private static boolean primitiveOrString(Compilation compilation, TreePath path) {
        var type = compilation.trees.getTypeMirror(path);
        return type != null && (type.getKind().isPrimitive() || "java.lang.String".equals(type.toString()));
    }

    /** The innermost expression statement or variable declaration that holds the cursor, or null. */
    public static TreePath statementAt(Compilation compilation, CompilationUnitTree unit, int cursor) {
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree == null) {
                    return null;
                }
                if (tree instanceof StatementTree
                        && (tree instanceof ExpressionStatementTree || tree instanceof VariableTree)
                        && compilation.start(unit, tree) <= cursor
                        && cursor <= compilation.end(unit, tree)) {
                    found[0] = new TreePath(getCurrentPath(), tree);
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        return found[0];
    }
}
