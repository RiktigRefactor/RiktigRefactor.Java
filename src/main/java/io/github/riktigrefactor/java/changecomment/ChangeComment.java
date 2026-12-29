package io.github.riktigrefactor.java.changecomment;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import java.util.List;
import java.util.Map;

/** Replaces one whole comment with another, or deletes it, and compares the code that the compiler reads. */
public final class ChangeComment {
    private ChangeComment() {}

    /** @param newText the new comment, or null to delete the old one, which is Remove Comment */
    public static Outcome run(Map<String, String> sources, String file, int start, int end, String newText) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        if (!compilation.unitsByFile.containsKey(file)) {
            return Outcome.refuse(
                    RefusalCodes.UNSUPPORTED_PLACE,
                    "The file is not in the program that the tool analyzes, such as the module-info.java of a build of"
                            + " several parts.",
                    file,
                    start,
                    end);
        }
        Outcome planned = CommentEdit.plan(file, sources.get(file), start, end, newText);
        return planned instanceof Outcome.Success success ? checked(compilation, file, success) : planned;
    }

    /** The deliberately naive Change Comment: replaces the text of the range with no checks. */
    public static Outcome runNaive(Map<String, String> sources, String file, int start, int end, String newText) {
        return new Outcome.Success(List.of(new TextEdit(file, start, end, newText == null ? "" : newText)), List.of());
    }

    private static Outcome checked(Compilation original, String file, Outcome.Success success) {
        TextEdit edit = success.edits().getFirst();
        Compilation edited = Compilation.analyze(TextEdit.apply(original.sources, success.edits()));
        if (!edited.errors.isEmpty()) {
            return Outcome.refuse(
                    RefusalCodes.WOULD_INTRODUCE_ERRORS,
                    "The result would not compile: " + edited.messageOf(edited.firstError()),
                    file,
                    edit.start(),
                    edit.end());
        }
        if (!CodeOutsideComments.tree(original, file).equals(CodeOutsideComments.tree(edited, file))) {
            return Outcome.refuse(
                    RefusalCodes.CODE_WOULD_CHANGE,
                    "The compiler would read other code after the edit.",
                    file,
                    edit.start(),
                    edit.end());
        }
        if (!CodeOutsideComments.deprecations(original, file).equals(CodeOutsideComments.deprecations(edited, file))) {
            return Outcome.refuse(
                    RefusalCodes.COMMENT_READ_BY_LANGUAGE,
                    "After the edit, the compiler would read a `@deprecated` for another declaration.",
                    file,
                    edit.start(),
                    edit.end());
        }
        return success;
    }

    /** Where the code starts on the line below the comment at the position, when that is alone on its lines, or -1. */
    public static int placeOfDeclarationBelow(String text, int position) {
        int start = position;
        while (start < text.length() && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        SourceLines lines = SourceLines.of(text);
        WholeComment comment = WholeComment.at(start, WholeComment.allIn(lines));
        if (comment == null
                || comment.lastLine() == lines.last()
                || !lines.isBlank(lines.get(comment.firstLine()).start(), comment.start())
                || !lines.isBlank(comment.end(), lines.get(comment.lastLine()).end())
                || lines.isBlank(comment.lastLine() + 1)) {
            return -1;
        }
        SourceLines.Line next = lines.get(comment.lastLine() + 1);
        return next.end()
                - text.substring(next.start(), next.end()).stripLeading().length();
    }
}
