package io.github.riktigrefactor.java.extractiife;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import io.github.riktigrefactor.java.extraction.Captures;
import io.github.riktigrefactor.java.extraction.Selection;
import io.github.riktigrefactor.java.extraction.SelectionPreconditions;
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
        IifeWriter writer = new IifeWriter(compilation, file, selection, captures, naive);
        Outcome generated = writer.write();
        if (generated instanceof Outcome.Refused refused) {
            return naive ? generated : refused;
        }
        List<TextEdit> edits = ((Outcome.Success) generated).edits();
        if (naive) {
            return generated;
        }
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
        return generated;
    }

    private Outcome refuse(String code, String message) {
        return Outcome.refuse(code, message, file, selection.start(), selection.end());
    }
}
