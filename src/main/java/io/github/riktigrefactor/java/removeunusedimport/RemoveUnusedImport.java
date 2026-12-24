package io.github.riktigrefactor.java.removeunusedimport;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deletes the import declaration at the cursor when nothing in the workspace depends on it. */
public final class RemoveUnusedImport {
    private static final Pattern DOCUMENTATION_COMMENT = Pattern.compile("/\\*\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern DOCUMENTATION_REFERENCE =
            Pattern.compile("@(link|linkplain|see|throws|exception|value|snippet)");

    private RemoveUnusedImport() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive Remove Unused Import: deletes the declaration with no checks. */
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
        ImportTree target = null;
        for (ImportTree declaration : unit.getImports()) {
            if (compilation.start(unit, declaration) <= cursor && cursor <= compilation.end(unit, declaration)) {
                target = declaration;
            }
        }
        if (target == null) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL, "The cursor is not on an import declaration.", file, cursor, cursor);
        }
        int start = (int) compilation.start(unit, target);
        int end = (int) compilation.end(unit, target);
        String qualified = target.getQualifiedIdentifier().toString();
        String simpleName = qualified.substring(qualified.lastIndexOf('.') + 1);
        if (!naive) {
            Matcher comments = DOCUMENTATION_COMMENT.matcher(text);
            while (comments.find()) {
                String comment = comments.group();
                boolean mentions = comment.contains("\\u")
                        || ("*".equals(simpleName)
                                ? DOCUMENTATION_REFERENCE.matcher(comment).find()
                                : Pattern.compile("\\b" + Pattern.quote(simpleName) + "\\b")
                                        .matcher(comment)
                                        .find());
                if (mentions) {
                    return Outcome.refuse(
                            RefusalCodes.IMPORT_USED_IN_DOCUMENTATION,
                            "A documentation comment may refer to what the import names.",
                            file,
                            start,
                            end);
                }
            }
        }
        int removeStart = start;
        int removeEnd = end;
        int lineStart = text.lastIndexOf('\n', start - 1) + 1;
        int lineEnd = text.indexOf('\n', end);
        if (lineEnd >= 0
                && text.substring(lineStart, start).isBlank()
                && text.substring(end, lineEnd).isBlank()) {
            removeStart = lineStart;
            removeEnd = lineEnd + 1;
        }
        List<TextEdit> edits = List.of(new TextEdit(file, removeStart, removeEnd, ""));
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.IMPORT_IN_USE,
                Verification.Mode.STRUCTURAL,
                Bindings.Binding::binding);
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return Results.success(compilation, edits);
    }
}
