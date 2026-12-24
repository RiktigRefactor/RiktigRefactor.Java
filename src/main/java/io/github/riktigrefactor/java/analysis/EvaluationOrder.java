package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.ArrayAccessTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.InstanceOfTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;

/**
 * Decides whether an expression can be evaluated in a new statement placed just before the statement that contains it
 * (correctness-and-refusal-principles.md, Evaluation order): it must be evaluated exactly once whenever that statement runs, and everything the
 * statement evaluates before it must be unable to see the difference.
 */
public final class EvaluationOrder {
    /** {@code problem} is null when hoisting is safe; {@code statement} is the statement to insert before. */
    public record Result(String problem, TreePath statement) {}

    private EvaluationOrder() {}

    public static Result check(Compilation compilation, TreePath expression) {
        Support support = new Support(compilation);
        List<TreePath> before = new ArrayList<>();
        TreePath child = expression;
        TreePath parent = expression.getParentPath();
        while (!(parent.getLeaf() instanceof StatementTree)) {
            String problem = beforeOf(parent, child, before);
            if (problem != null) {
                return new Result(problem, null);
            }
            child = parent;
            parent = parent.getParentPath();
        }
        TreePath statement = parent;
        String problem = statementProblem(statement, child.getLeaf());
        if (problem != null) {
            return new Result(problem, null);
        }
        Tree container = statement.getParentPath().getLeaf();
        List<? extends StatementTree> siblings = switch (container) {
            case BlockTree block -> block.getStatements();
            case CaseTree caseTree -> caseTree.getStatements();
            default -> null;
        };
        if (siblings == null) {
            return new Result("The statement is not directly in a block, so no statement can go before it.", null);
        }
        if (statement.getLeaf() instanceof ExpressionStatementTree call
                && call.getExpression() instanceof MethodInvocationTree invocation
                && invocation.getMethodSelect() instanceof IdentifierTree name
                && (name.getName().contentEquals("this") || name.getName().contentEquals("super"))) {
            return new Result("A constructor call must be the first statement.", null);
        }
        if (statement.getLeaf() instanceof VariableTree) {
            int index = siblings.indexOf(statement.getLeaf());
            if (index >= 0 && sharesDeclaration(compilation, statement, siblings, index)) {
                return new Result(
                        "The statement is one declarator of a declaration that declares several variables.", null);
            }
        }
        boolean selectionStable = support.isSideEffectFree(expression)
                && !(compilation.trees.getElement(expression) instanceof Element e
                        && isWrittenIn(compilation, support, statement, e))
                && isLocalOrLiteral(compilation, expression);
        if (!selectionStable) {
            for (TreePath earlier : before) {
                if (!support.isSideEffectFree(earlier) || support.isBoxed(earlier)) {
                    return new Result(
                            "Something evaluated before the expression in its statement may have an effect, or may depend on it.",
                            null);
                }
                Element element = compilation.trees.getElement(earlier);
                if (element != null && isWrittenIn(compilation, support, statement, element)) {
                    return new Result("A variable read before the expression is assigned in the same statement.", null);
                }
            }
        }
        return new Result(null, statement);
    }

    private static boolean isLocalOrLiteral(Compilation compilation, TreePath path) {
        Tree tree = path.getLeaf();
        return tree instanceof com.sun.source.tree.LiteralTree || tree instanceof IdentifierTree;
    }

    private static boolean isWrittenIn(Compilation compilation, Support support, TreePath statement, Element element) {
        return support.assignedLocals(statement).contains(element);
    }

    private static boolean sharesDeclaration(
            Compilation compilation, TreePath statement, List<? extends StatementTree> siblings, int index) {
        String file = compilation.fileOfUnit.get(statement.getCompilationUnit());
        String text = compilation.sources.get(file);
        var unit = statement.getCompilationUnit();
        long start = compilation.start(unit, siblings.get(index));
        long end = compilation.end(unit, siblings.get(index));
        int before = (int) start - 1;
        while (before >= 0 && Character.isWhitespace(text.charAt(before))) {
            before--;
        }
        int after = (int) end;
        while (after < text.length() && Character.isWhitespace(text.charAt(after))) {
            after++;
        }
        return (before >= 0 && text.charAt(before) == ',') || (after < text.length() && text.charAt(after) == ',');
    }

    private static String statementProblem(TreePath statement, Tree child) {
        return switch (statement.getLeaf()) {
            case ExpressionStatementTree s -> null;
            case ReturnTree s -> null;
            case ThrowTree s -> null;
            case VariableTree s -> null;
            case IfTree s -> s.getCondition() == child ? null : "The expression is not in the condition.";
            case SwitchTree s -> s.getExpression() == child ? null : "The expression is in a switch arm.";
            case EnhancedForLoopTree s ->
                s.getExpression() == child ? null : "The expression is in the body of a loop.";
            default -> "The expression may be evaluated several times or not at all in this kind of statement.";
        };
    }

    /** Adds the expressions evaluated before {@code child} within {@code parent}; returns why that is unsupported. */
    private static String beforeOf(TreePath parent, TreePath child, List<TreePath> before) {
        Tree p = parent.getLeaf();
        Tree c = child.getLeaf();
        switch (p) {
            case ParenthesizedTree t -> {}
            case TypeCastTree t -> {}
            case InstanceOfTree t -> {}
            case UnaryTree t -> {
                if (switch (t.getKind()) {
                    case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> true;
                    default -> false;
                }) {
                    return "The expression is the target of an increment or decrement.";
                }
            }
            case BinaryTree t -> {
                if (t.getRightOperand() == c) {
                    if (t.getKind() == Tree.Kind.CONDITIONAL_AND || t.getKind() == Tree.Kind.CONDITIONAL_OR) {
                        return "The expression is after the first operand of a short-circuit operator, so it may not be evaluated.";
                    }
                    before.add(new TreePath(parent, t.getLeftOperand()));
                }
            }
            case ConditionalExpressionTree t -> {
                if (t.getCondition() != c) {
                    return "The expression is in a branch of a conditional expression, so it may not be evaluated.";
                }
            }
            case MemberSelectTree t -> {}
            case MethodInvocationTree t -> {
                if (t.getMethodSelect() != c) {
                    if (t.getMethodSelect() instanceof MemberSelectTree select) {
                        before.add(new TreePath(new TreePath(parent, select), select.getExpression()));
                    }
                    for (ExpressionTree argument : t.getArguments()) {
                        if (argument == c) {
                            break;
                        }
                        before.add(new TreePath(parent, argument));
                    }
                }
            }
            case NewClassTree t -> {
                if (t.getEnclosingExpression() != null && t.getEnclosingExpression() != c) {
                    before.add(new TreePath(parent, t.getEnclosingExpression()));
                }
                for (ExpressionTree argument : t.getArguments()) {
                    if (argument == c) {
                        break;
                    }
                    before.add(new TreePath(parent, argument));
                }
            }
            case ArrayAccessTree t -> {
                if (t.getIndex() == c) {
                    before.add(new TreePath(parent, t.getExpression()));
                }
            }
            case NewArrayTree t -> {
                List<ExpressionTree> all = new ArrayList<>(t.getDimensions());
                if (t.getInitializers() != null) {
                    all.addAll(t.getInitializers());
                }
                for (ExpressionTree item : all) {
                    if (item == c) {
                        break;
                    }
                    before.add(new TreePath(parent, item));
                }
            }
            case AssignmentTree t -> {
                if (t.getVariable() == c) {
                    return "The expression is the target of an assignment.";
                }
                before.add(new TreePath(parent, t.getVariable()));
            }
            case CompoundAssignmentTree t -> {
                if (t.getVariable() == c) {
                    return "The expression is the target of an assignment.";
                }
                before.add(new TreePath(parent, t.getVariable()));
            }
            default -> {
                return "The expression is in a context (" + p.getKind()
                        + ") where its evaluation order or count is not modeled.";
            }
        }
        return null;
    }

    /** Whether the declared kind of element is a local variable or parameter. */
    static boolean isLocal(Element element) {
        return element != null
                && (element.getKind() == ElementKind.LOCAL_VARIABLE || element.getKind() == ElementKind.PARAMETER);
    }
}
