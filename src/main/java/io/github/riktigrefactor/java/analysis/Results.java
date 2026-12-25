package io.github.riktigrefactor.java.analysis;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The success of a refactoring whose edits have passed their checks. */
public final class Results {
    private Results() {}

    public static Outcome.Success success(Compilation original, List<TextEdit> edits) {
        return success(original, edits, List.of());
    }

    public static Outcome.Success success(Compilation original, List<TextEdit> edits, List<Warning> warnings) {
        List<Warning> all = new ArrayList<>(warnings);
        all.addAll(lostComments(original, edits));
        all.addAll(DocLinks.thatWouldChange(original, edits));
        return new Outcome.Success(edits, all);
    }

    /** A warning for each comment of the workspace that no file of the result has. */
    private static List<Warning> lostComments(Compilation original, List<TextEdit> edits) {
        Map<String, Integer> remaining = new HashMap<>();
        for (String edited : TextEdit.apply(original.sources, edits).values()) {
            Comments.in(edited).forEach(comment -> remaining.merge(comment.text(), 1, Integer::sum));
        }
        List<Warning> warnings = new ArrayList<>();
        for (var entry : original.sources.entrySet()) {
            for (Comments.Comment comment : Comments.in(entry.getValue())) {
                if (remaining.merge(editedText(comment, entry.getKey(), entry.getValue(), edits), -1, Integer::sum)
                        < 0) {
                    warnings.add(new Warning(
                            WarningCodes.COMMENT_LOST,
                            "This comment is dropped: " + comment.text().strip(),
                            entry.getKey(),
                            comment.start(),
                            comment.end()));
                }
            }
        }
        return warnings;
    }

    /** The comment as it is after the edits inside it, such as of a reference to a renamed declaration. */
    private static String editedText(Comments.Comment comment, String file, String text, List<TextEdit> edits) {
        List<TextEdit> inside = edits.stream()
                .filter(edit -> edit.file().equals(file)
                        && edit.end() > edit.start()
                        && comment.start() < edit.start()
                        && edit.end() <= comment.end())
                .toList();
        return inside.isEmpty()
                ? comment.text()
                : Comments.in(TextEdit.applyWithin(text, comment.start(), comment.end(), inside))
                        .getFirst()
                        .text();
    }
}
