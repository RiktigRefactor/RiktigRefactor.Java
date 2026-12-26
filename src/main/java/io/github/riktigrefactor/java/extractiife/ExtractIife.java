package io.github.riktigrefactor.java.extractiife;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.LintWarnings;
import io.github.riktigrefactor.java.analysis.LintWarnings.Range;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import io.github.riktigrefactor.java.extraction.Captures;
import io.github.riktigrefactor.java.extraction.Selection;
import io.github.riktigrefactor.java.extraction.SelectionPreconditions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Wraps an expression or whole statements in an immediately-invoked lambda. Java lambdas capture effectively final
 * locals by value, so the lambda captures them directly instead of taking parameters, and refuses when a captured local
 * is not effectively final or is written.
 */
public final class ExtractIife {
    private static final SelectionPreconditions.FunctionWording LAMBDA =
            new SelectionPreconditions.FunctionWording("a lambda", "the lambda");

    private final Compilation compilation;
    private final String file;
    private final Selection selection;

    private ExtractIife(Compilation compilation, String file, Selection selection) {
        this.compilation = compilation;
        this.file = file;
        this.selection = selection;
    }

    public static Outcome run(Map<String, String> sources, String file, int start, int end) {
        return run(sources, file, start, end, false);
    }

    /** The deliberately naive Extract Non-capturing Lambda / IIFE: wraps the selection with no precondition checks and no verification. */
    public static Outcome runNaive(Map<String, String> sources, String file, int start, int end) {
        return run(sources, file, start, end, true);
    }

    private static Outcome run(Map<String, String> sources, String file, int start, int end, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Selection selection = Selection.find(prepared.compilation(), file, start, end);
        if (selection == null) {
            return Outcome.refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The selection is not exactly one expression, or whole statements of one block.",
                    file,
                    start,
                    end,
                    "Select a complete expression, or complete statements from the same block.");
        }
        return new ExtractIife(prepared.compilation(), file, selection).extract(naive);
    }

    private Outcome extract(boolean naive) {
        Captures captures = Captures.analyze(compilation, file, selection);
        if (!naive) {
            Outcome refusal = new SelectionPreconditions(compilation, file, selection, LAMBDA).refusal(captures);
            if (refusal != null) {
                return refusal;
            }
            if (!captures.superUses.isEmpty()) {
                return refuse(
                        RefusalCodes.SUPER_ACCESS, "The selection uses `super`, which a parameter can't stand for.");
            }
            if (!captures.outerInstanceMembers.isEmpty()) {
                return refuse(
                        RefusalCodes.OUTER_INSTANCE_ACCESS,
                        "The selection uses '" + captures.outerInstanceMembers.getFirst()
                                + "', a member of an enclosing instance, which can't be passed in as a parameter.");
            }
        }
        Outcome outcome = write(captures, naive, List.of());
        if (naive || !(outcome instanceof Outcome.Success success)) {
            return outcome;
        }
        List<TextEdit> suppressing = editsThatSuppressNewWarnings(success.edits());
        if (suppressing.isEmpty()) {
            return outcome;
        }
        Outcome withoutNewWarnings = write(captures, false, suppressing);
        return withoutNewWarnings instanceof Outcome.Success ? withoutNewWarnings : outcome;
    }

    private Outcome write(Captures captures, boolean naive, List<TextEdit> suppressing) {
        IifeWriter writer = new IifeWriter(compilation, file, selection, captures, naive);
        Outcome generated = writer.write();
        if (generated instanceof Outcome.Refused refused) {
            return naive ? generated : refused;
        }
        if (naive) {
            return generated;
        }
        List<TextEdit> edits = new ArrayList<>(((Outcome.Success) generated).edits());
        edits.addAll(suppressing);
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> switch (String.valueOf(error.getCode())) {
                    case "compiler.err.unreported.exception.need.to.catch.or.throw" -> RefusalCodes.CHECKED_EXCEPTION;
                    case "compiler.err.cant.ref.non.effectively.final.var" -> RefusalCodes.NOT_EFFECTIVELY_FINAL;
                    default -> RefusalCodes.WOULD_INTRODUCE_ERRORS;
                },
                Verification.Mode.STRICT,
                writer::expectedAfter);
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return new Outcome.Success(edits, ((Outcome.Success) generated).warnings());
    }

    /**
     * The lambda's signature can name a type, such as a deprecated or raw one, whose warning a declaration elsewhere
     * suppresses. The smallest declaration around the new code then suppresses it too.
     */
    private List<TextEdit> editsThatSuppressNewWarnings(List<TextEdit> edits) {
        TreePath member = selection.roots().getFirst();
        while (!(member.getLeaf() instanceof MethodTree) && !isAField(member)) {
            member = member.getParentPath();
            if (member == null || member.getLeaf() instanceof ClassTree) {
                // An initializer block has no place for an annotation.
                return List.of();
            }
        }
        Range before = rangeOf(member);
        List<String> added = LintWarnings.added(
                compilation,
                before,
                TextEdit.apply(compilation.sources, edits),
                List.of(LintWarnings.placeOfCodeAround(before, edits)));
        if (added.isEmpty()) {
            return List.of();
        }
        TreePath declaration = selection.roots().getFirst();
        while (declaration != member) {
            boolean isALocal = declaration.getLeaf() instanceof VariableTree
                    && declaration.getParentPath().getLeaf() instanceof BlockTree;
            if (isALocal && hasAllNewWarnings(rangeOf(declaration), before, edits, added)) {
                break;
            }
            declaration = declaration.getParentPath();
        }
        var unit = declaration.getCompilationUnit();
        int start = (int) rangeOf(declaration).start();
        String text = compilation.sources.get(file);
        String line = text.substring(text.lastIndexOf('\n', start - 1) + 1, start);
        ModifiersTree modifiers = declaration.getLeaf() instanceof MethodTree method
                ? method.getModifiers()
                : ((VariableTree) declaration.getLeaf()).getModifiers();
        return LintWarnings.suppress(compilation, unit, modifiers, start, added, line.isBlank() ? "\n" + line : " ");
    }

    private boolean hasAllNewWarnings(Range declaration, Range member, List<TextEdit> edits, List<String> categories) {
        return LintWarnings.areAllIn(
                TextEdit.apply(compilation.sources, edits),
                LintWarnings.placeOfCodeAround(member, edits),
                LintWarnings.placeOfCodeAround(declaration, edits),
                categories);
    }

    private static boolean isAField(TreePath path) {
        return path.getLeaf() instanceof VariableTree && path.getParentPath().getLeaf() instanceof ClassTree;
    }

    private Range rangeOf(TreePath path) {
        var unit = path.getCompilationUnit();
        return new Range(file, compilation.start(unit, path.getLeaf()), compilation.end(unit, path.getLeaf()));
    }

    private Outcome refuse(String code, String message) {
        return Outcome.refuse(code, message, file, selection.start(), selection.end());
    }
}
