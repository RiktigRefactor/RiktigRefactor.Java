package io.github.riktigrefactor.java.changecomment;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.TextEdit;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Finds the edit of one comment that leaves the tokens of the file as they are, or the reason not to make it. */
final class CommentEdit {
    private final String file;
    private final String text;
    private final SourceLines lines;
    private final List<WholeComment> comments;

    private CommentEdit(String file, String text) {
        this.file = file;
        this.text = text;
        this.lines = SourceLines.of(text);
        this.comments = WholeComment.allIn(lines);
    }

    /** @param newText the new comment, or null to delete the old one */
    static Outcome plan(String file, String text, int start, int end, String newText) {
        return new CommentEdit(file, text).plan(start, end, newText);
    }

    private Outcome plan(int selectionStart, int selectionEnd, String newText) {
        int start = selectionStart;
        int end = selectionEnd;
        while (start < end && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        WholeComment old = WholeComment.at(start, comments);
        if (old == null) {
            return Outcome.refuse(
                    RefusalCodes.NOT_ONE_WHOLE_COMMENT,
                    "The range does not start with a comment.",
                    file,
                    selectionStart,
                    selectionEnd,
                    "Select exactly one whole comment.");
        }
        if (old.start() != start || old.end() != end) {
            return refuse(
                    old,
                    RefusalCodes.NOT_ONE_WHOLE_COMMENT,
                    "The range is not exactly one whole comment. The whole comment at its start is:\n" + old.text(),
                    "Select all of it and nothing else. To keep some of its lines, use change-comment with them in the"
                            + " new text.");
        }
        if (CommentsOfTheLanguage.isRead(old)) {
            return refuseAsRead(old, "The old comment is one");
        }
        return newText == null ? planRemoval(old) : planChange(old, newText);
    }

    private Outcome planRemoval(WholeComment old) {
        CommentLayout.Span span = CommentLayout.spanToDelete(lines, old);
        Outcome withoutSpace = edit(old, span, "", null);
        boolean joinsTokens = withoutSpace instanceof Outcome.Refused refused
                && RefusalCodes.CODE_WOULD_CHANGE.equals(refused.reason().code());
        return joinsTokens ? edit(old, span, " ", null) : withoutSpace;
    }

    private Outcome planChange(WholeComment old, String newText) {
        if (newText.isBlank()) {
            return refuse(
                    old,
                    RefusalCodes.NEW_TEXT_NOT_ONE_COMMENT,
                    "The new text is empty.",
                    "To delete the comment, use remove-comment.");
        }
        if (Lexer.hasInvalidUnicodeEscape(newText)) {
            return refuse(
                    old,
                    RefusalCodes.NEW_TEXT_NOT_ONE_COMMENT,
                    "The new text has a \\u without four hexadecimal digits after it, which is an error also in a"
                            + " comment.",
                    "Write the backslash twice, or leave it out.");
        }
        if (Lexer.firstUnsupportedUnicodeEscape(newText) >= 0) {
            return refuse(
                    old,
                    RefusalCodes.UNICODE_ESCAPE,
                    "The new text has a Unicode escape for a quote, backslash, `*`, `/` or line break, which can end a"
                            + " comment and which the tool does not support.",
                    "Write the character itself.");
        }
        String newComment = CommentLayout.forNewText(newText, lines, old);
        if (newComment.equals(old.text())) {
            return refuse(old, RefusalCodes.COMMENT_UNCHANGED, "The comment already has that text.", null);
        }
        CommentLayout.Span span = CommentLayout.spanToReplace(lines, old);
        List<WholeComment> after =
                WholeComment.allIn(text.substring(0, span.start()) + newComment + text.substring(span.end()));
        WholeComment written = WholeComment.at(span.start(), after);
        if (written == null || written.start() != span.start() || written.end() != span.start() + newComment.length()) {
            return refuse(
                    old,
                    RefusalCodes.NEW_TEXT_NOT_ONE_COMMENT,
                    "The new text would not be one whole comment in the file: it has a line that is no comment, ends"
                            + " before its end or goes on in the code after it, forms one comment with those beside it,"
                            + " or has a line that a tool reads, which is a comment of its own.",
                    "Give one block comment, or lines that all start with `//`, or all with `///`, in the same column.");
        }
        if (CommentsOfTheLanguage.isRead(written)) {
            return refuseAsRead(old, "The new comment is one");
        }
        return edit(old, span, newComment, written);
    }

    /** @param written the new comment, or null when there is none */
    private Outcome edit(WholeComment old, CommentLayout.Span span, String replacement, WholeComment written) {
        boolean isDocumentation = CommentsOfTheLanguage.isDocumentation(old)
                || written != null && CommentsOfTheLanguage.isDocumentation(written);
        WholeComment read =
                CommentsOfTheLanguage.besideOneThatIsRead(old, isDocumentation, comments, Lexer.tokenize(text));
        if (read != null) {
            return refuseAsRead(old, "Beside the comment is one");
        }
        String after = text.substring(0, span.start()) + replacement + text.substring(span.end());
        if (!CommentsOfTheLanguage.directivesIn(text).equals(CommentsOfTheLanguage.directivesIn(after))) {
            return refuseAsRead(old, "The edit changes a line");
        }
        // A character that UTF-8 has not, such as half of a pair, would be written as another one.
        boolean canBeWritten = StandardCharsets.UTF_8.newEncoder().canEncode(replacement);
        if (!canBeWritten || !CodeOutsideComments.tokens(text).equals(CodeOutsideComments.tokens(after))) {
            return refuse(
                    old, RefusalCodes.CODE_WOULD_CHANGE, "The compiler would read other code after the edit.", null);
        }
        return new Outcome.Success(
                List.of(new TextEdit(file, span.start(), span.end(), replacement)), warningsAbout(old, written));
    }

    private Outcome refuseAsRead(WholeComment old, String which) {
        return refuse(
                old,
                RefusalCodes.COMMENT_READ_BY_LANGUAGE,
                which + " that changes the program: a documentation comment with a tag such as `@deprecated`, which the"
                        + " compiler writes to the class file, or of a Maven plugin; the body of a native method for GWT"
                        + " or J2ObjC; or a directive of JBang, such as `//DEPS`.",
                "Change it by hand, as a change of the program.");
    }

    private Outcome refuse(WholeComment old, String code, String message, String suggestion) {
        return Outcome.refuse(code, message, file, old.start(), old.end(), suggestion);
    }

    private List<Warning> warningsAbout(WholeComment old, WholeComment written) {
        List<Warning> warnings = new ArrayList<>();
        addWarning(warnings, "old", old, old);
        if (written != null) {
            addWarning(warnings, "new", written, old);
        }
        return warnings;
    }

    private void addWarning(List<Warning> warnings, String which, WholeComment comment, WholeComment place) {
        String tool = CommentsOfTools.toolThatReads(comment.text());
        if (tool != null) {
            String firstLine = comment.text().lines().findFirst().orElseThrow();
            warnings.add(new Warning(
                    WarningCodes.TOOL_MAY_READ_COMMENT,
                    "The " + which + " comment is one that " + tool + " may read: " + firstLine,
                    file,
                    place.start(),
                    place.end()));
        }
    }
}
