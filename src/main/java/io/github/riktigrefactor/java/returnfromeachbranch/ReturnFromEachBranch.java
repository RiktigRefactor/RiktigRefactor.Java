package io.github.riktigrefactor.java.returnfromeachbranch;

import io.github.riktigrefactor.java.analysis.Results;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;

/**
 * Replaces {@code name = value;} at the end of each branch of an if/else chain with {@code return value;}, when
 * {@code return name;} comes right after the chain. The cursor is on the {@code if}.
 */
public final class ReturnFromEachBranch {
    private final Compilation compilation;
    private final String file;
    private final CompilationUnitTree unit;
    private final List<TextEdit> edits = new ArrayList<>();
    private final List<long[]> replacedAssignmentRanges = new ArrayList<>();
    private Element variable;
    private String failure;

    private ReturnFromEachBranch(Compilation compilation, String file) {
        this.compilation = compilation;
        this.file = file;
        this.unit = compilation.unitsByFile.get(file);
    }

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive version: rewrites the branches without checking the variable's uses or types. */
    public static Outcome runNaive(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, true);
    }

    private static Outcome run(Map<String, String> sources, String file, int cursor, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        return new ReturnFromEachBranch(prepared.compilation(), file).rewrite(cursor, naive);
    }

    private Outcome rewrite(int cursor, boolean naive) {
        TreePath ifPath = findIf(cursor);
        if (ifPath == null) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The cursor is not on an if statement that is followed by a return.",
                    cursor);
        }
        List<? extends StatementTree> siblings =
                statementsOf(ifPath.getParentPath().getLeaf());
        int index = siblings == null ? -1 : siblings.indexOf(ifPath.getLeaf());
        if (index < 0
                || index + 1 >= siblings.size()
                || !(siblings.get(index + 1) instanceof ReturnTree finalReturn)
                || !(finalReturn.getExpression() instanceof IdentifierTree returned)) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The if statement must be followed directly by 'return name;'.",
                    cursor);
        }
        variable =
                compilation.trees.getElement(new TreePath(new TreePath(ifPath.getParentPath(), finalReturn), returned));
        if (variable == null || variable.getKind() != ElementKind.LOCAL_VARIABLE) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The returned name is not a local variable.", cursor);
        }
        if (!naive) {
            Outcome refusal = checkContext(ifPath, finalReturn, cursor);
            if (refusal != null) {
                return refusal;
            }
        }
        visit(ifPath, (IfTree) ifPath.getLeaf(), naive);
        if (failure != null) {
            return refuse(RefusalCodes.INVALID_SELECTION, failure, cursor);
        }
        if (edits.isEmpty()) {
            return refuse(RefusalCodes.INVALID_SELECTION, "No branch assigns the variable.", cursor);
        }
        int ifEnd = (int) compilation.end(unit, ifPath.getLeaf());
        int returnStart = (int) compilation.start(unit, finalReturn);
        int returnEnd = (int) compilation.end(unit, finalReturn);
        boolean onlyWhitespaceBetween =
                compilation.sources.get(file).substring(ifEnd, returnStart).isBlank();
        edits.add(new TextEdit(file, onlyWhitespaceBetween ? ifEnd : returnStart, returnEnd, ""));
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                old -> isReplacedAssignment(old) ? Verification.IGNORE : old.binding());
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return Results.success(compilation, edits);
    }

    private boolean isReplacedAssignment(io.github.riktigrefactor.java.analysis.Bindings.Binding old) {
        for (long[] range : replacedAssignmentRanges) {
            if (old.start() == range[0] && old.end() == range[1]) {
                return true;
            }
        }
        return false;
    }

    private Outcome checkContext(TreePath ifPath, ReturnTree finalReturn, int cursor) {
        TreePath methodPath = null;
        for (TreePath p = ifPath; p != null; p = p.getParentPath()) {
            Tree leaf = p.getLeaf();
            if (leaf instanceof TryTree tryTree && tryTree.getFinallyBlock() != null) {
                return refuse(
                        RefusalCodes.EVALUATION_ORDER, "A finally block could observe the variable's value.", cursor);
            }
            if (leaf instanceof com.sun.source.tree.LambdaExpressionTree
                    || leaf instanceof com.sun.source.tree.ClassTree) {
                break;
            }
            if (leaf instanceof MethodTree) {
                methodPath = p;
                break;
            }
        }
        if (methodPath == null
                || !(compilation.trees.getElement(methodPath)
                        instanceof javax.lang.model.element.ExecutableElement method)) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The if statement is not directly in a method.", cursor);
        }
        TreePath declaration = compilation.trees.getPath(variable);
        if (declaration == null
                || !(declaration.getLeaf() instanceof VariableTree declared)
                || declared.getType() == null) {
            return refuse(
                    RefusalCodes.TYPE_NOT_NAMEABLE, "The variable's type is not written in its declaration.", cursor);
        }
        if (!compilation.types.isSameType(variable.asType(), method.getReturnType())) {
            return refuse(
                    RefusalCodes.TARGET_TYPED_EXPRESSION,
                    "The variable's type differs from the method's return type, so the conversion of the value could change.",
                    cursor);
        }
        return null;
    }

    private void visit(TreePath parent, IfTree tree, boolean naive) {
        if (tree.getElseStatement() == null) {
            failure = "Every if in the chain needs an else.";
            return;
        }
        branch(new TreePath(parent, tree.getThenStatement()), tree.getThenStatement(), naive);
        StatementTree otherwise = tree.getElseStatement();
        if (otherwise instanceof IfTree nested) {
            visit(new TreePath(parent, nested), nested, naive);
        } else {
            branch(new TreePath(parent, otherwise), otherwise, naive);
        }
    }

    private void branch(TreePath path, StatementTree branch, boolean naive) {
        StatementTree last = branch;
        if (branch instanceof BlockTree block) {
            if (block.getStatements().isEmpty()) {
                failure = "A branch is empty.";
                return;
            }
            last = block.getStatements().getLast();
        }
        if (last instanceof ReturnTree || last instanceof ThrowTree) {
            return;
        }
        if (last instanceof ExpressionStatementTree statement
                && statement.getExpression() instanceof AssignmentTree assignment
                && assignment.getVariable() instanceof IdentifierTree target
                && variable.equals(compilation.trees.getElement(new TreePath(path, target)))) {
            int start = (int) compilation.start(unit, last);
            int valueStart = (int) compilation.start(unit, assignment.getExpression());
            edits.add(new TextEdit(file, start, valueStart, "return "));
            replacedAssignmentRanges.add(new long[] {start, compilation.end(unit, assignment)});
            return;
        }
        failure = "A branch does not end by assigning the variable, returning, or throwing.";
    }

    private TreePath findIf(int cursor) {
        TreePath[] found = new TreePath[1];
        new com.sun.source.util.TreePathScanner<Void, Void>() {
            @Override
            public Void visitIf(IfTree node, Void unused) {
                if (compilation.start(unit, node) <= cursor && cursor <= compilation.end(unit, node)) {
                    found[0] = getCurrentPath();
                }
                return super.visitIf(node, unused);
            }
        }.scan(new TreePath(unit), null);
        TreePath outer = found[0];
        while (outer != null && outer.getParentPath().getLeaf() instanceof IfTree) {
            outer = outer.getParentPath();
        }
        // The innermost if at the cursor is found last; its chain's first if is the one to rewrite.
        return outer;
    }

    private static List<? extends StatementTree> statementsOf(Tree parent) {
        return switch (parent) {
            case BlockTree block -> block.getStatements();
            case com.sun.source.tree.CaseTree caseTree -> caseTree.getStatements();
            default -> null;
        };
    }

    private Outcome refuse(String code, String message, int cursor) {
        return Outcome.refuse(code, message, file, cursor, cursor);
    }
}
