package io.github.riktigrefactor.java.introduceguardclause;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.DoWhileLoopTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.lang.model.type.TypeKind;

/**
 * Un-nests {@code if (c) { A }} that ends a void method, constructor or loop body into
 * {@code if (!c) { return; } A} ({@code continue} in a loop body). The cursor is on the {@code if}.
 */
public final class IntroduceGuardClause {
    private IntroduceGuardClause() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive Introduce Guard Clause: skips the check that the if ends its block. */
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
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitIf(IfTree node, Void unused) {
                if (compilation.start(unit, node) <= cursor && cursor <= compilation.end(unit, node)) {
                    found[0] = getCurrentPath();
                }
                return super.visitIf(node, unused);
            }
        }.scan(new TreePath(unit), null);
        if (found[0] == null) {
            return Outcome.refuse(
                    RefusalCodes.INVALID_SELECTION, "The cursor is not on an if statement.", file, cursor, cursor);
        }
        TreePath ifPath = found[0];
        IfTree tree = (IfTree) ifPath.getLeaf();
        int start = (int) compilation.start(unit, tree);
        int end = (int) compilation.end(unit, tree);
        if (tree.getElseStatement() != null) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The if statement has an else branch.", file, start);
        }
        if (!(ifPath.getParentPath().getLeaf() instanceof BlockTree block)) {
            return refuse(
                    RefusalCodes.NO_STATEMENT_CONTEXT, "The if statement is not directly in a block.", file, start);
        }
        TreePath blockPath = ifPath.getParentPath();
        Tree owner = blockPath.getParentPath().getLeaf();
        String exit;
        if (owner instanceof MethodTree method
                && (method.getReturnType() == null
                        || (compilation.trees.getElement(blockPath.getParentPath())
                                        instanceof javax.lang.model.element.ExecutableElement e
                                && e.getReturnType().getKind() == TypeKind.VOID))) {
            exit = "return;";
        } else if (owner instanceof ForLoopTree
                || owner instanceof EnhancedForLoopTree
                || owner instanceof WhileLoopTree
                || owner instanceof DoWhileLoopTree) {
            exit = "continue;";
        } else {
            return refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The block is not the body of a void method, a constructor, or a loop.",
                    file,
                    start);
        }
        if (!naive && block.getStatements().getLast() != tree) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "Statements follow the if statement, so leaving early would skip them.",
                    file,
                    start);
        }
        List<? extends StatementTree> inner = tree.getThenStatement() instanceof BlockTree thenBlock
                ? thenBlock.getStatements()
                : List.of(tree.getThenStatement());
        if (inner.isEmpty()) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The if statement has an empty body.", file, start);
        }
        int innerStart = (int) compilation.start(unit, inner.getFirst());
        int innerEnd = (int) compilation.end(unit, inner.getLast());
        String innerText = text.substring(innerStart, innerEnd);
        String indentation = indentationBefore(text, start);
        if (indentation == null) {
            return refuse(
                    RefusalCodes.NO_STATEMENT_CONTEXT,
                    "The if statement shares its line with other code.",
                    file,
                    start);
        }
        if (!naive
                && (innerText.contains("\"\"\"")
                        || hasComment(text.substring(start, innerStart))
                        || hasComment(text.substring(innerEnd, end)))) {
            return refuse(
                    RefusalCodes.COMMENT_WOULD_BE_LOST,
                    "A text block or a comment between the parts would be changed or lost.",
                    file,
                    start);
        }
        ExpressionTree condition = ((ParenthesizedTree) tree.getCondition()).getExpression();
        int conditionStart = (int) compilation.start(unit, condition);
        int conditionEnd = (int) compilation.end(unit, condition);
        boolean simple = condition instanceof IdentifierTree
                || condition instanceof LiteralTree
                || condition instanceof MemberSelectTree
                || condition instanceof MethodInvocationTree
                || condition instanceof ParenthesizedTree;
        // The condition and the body stay outside the edited text, so that the verification compares them.
        List<TextEdit> edits = new ArrayList<>();
        edits.add(new TextEdit(file, start, conditionStart, simple ? "if (!" : "if (!("));
        edits.add(new TextEdit(
                file,
                conditionEnd,
                innerStart,
                (simple ? ")" : "))") + " {\n" + indentation + "    " + exit + "\n" + indentation + "}\n"
                        + indentation));
        for (int lineBreak = text.indexOf('\n', innerStart);
                lineBreak >= 0 && lineBreak < innerEnd;
                lineBreak = text.indexOf('\n', lineBreak + 1)) {
            if (text.startsWith("    ", lineBreak + 1) && lineBreak + 5 <= innerEnd) {
                edits.add(new TextEdit(file, lineBreak + 1, lineBreak + 5, ""));
            }
        }
        if (innerEnd < end) {
            edits.add(new TextEdit(file, innerEnd, end, ""));
        }
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                old -> old.start() < conditionStart && conditionEnd < old.end() && old.end() <= innerStart
                        ? Verification.IGNORE
                        : old.binding());
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return new Outcome.Success(edits, List.of());
    }

    private static boolean hasComment(String between) {
        return between.contains("//") || between.contains("/*");
    }

    private static String indentationBefore(String text, int position) {
        int lineStart = text.lastIndexOf('\n', position - 1) + 1;
        String indentation = text.substring(lineStart, position);
        return indentation.isBlank() ? indentation : null;
    }

    private static Outcome refuse(String code, String message, String file, int at) {
        return Outcome.refuse(code, message, file, at, at);
    }
}
