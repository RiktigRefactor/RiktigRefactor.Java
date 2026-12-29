package io.github.riktigrefactor.java.changecomment;

import io.github.riktigrefactor.java.analysis.Comments;
import java.util.ArrayList;
import java.util.List;

/**
 * A block comment, or a run of line comments on consecutive lines that start in the same column, as the specification's
 * change-comment.md defines it.
 *
 * @param end after its last character that is not whitespace
 * @param firstLine counted from 0, as is {@code lastLine}
 */
public record WholeComment(int start, int end, int firstLine, int lastLine, String text) {
    /** The comments of a source text, in order. */
    public static List<WholeComment> allIn(String source) {
        return allIn(SourceLines.of(source));
    }

    static List<WholeComment> allIn(SourceLines lines) {
        String source = lines.text();
        List<WholeComment> found = new ArrayList<>();
        String lastKind = "";
        int lastColumn = -1;
        for (Comments.Comment comment : Comments.in(source)) {
            String text = source.substring(comment.start(), comment.end()).stripTrailing();
            int end = comment.start() + text.length();
            int line = lines.at(comment.start());
            int lineStart = lines.get(line).start();
            int column = source.codePointCount(lineStart, comment.start());
            String kind = kindOf(text, column, line);
            WholeComment last = found.isEmpty() ? null : found.getLast();
            if (last != null
                    && last.lastLine == line - 1
                    && column == lastColumn
                    && kind.equals(lastKind)
                    && lines.isBlank(lineStart, comment.start())) {
                found.removeLast();
                found.add(new WholeComment(last.start, end, last.firstLine, line, source.substring(last.start, end)));
            } else {
                found.add(new WholeComment(comment.start(), end, line, lines.at(end), text));
            }
            lastKind = kind;
            lastColumn = column;
        }
        return found;
    }

    /** What the lines of one run have in common. No two block comments, or lines that something reads, have the same. */
    private static String kindOf(String text, int column, int line) {
        boolean isAlone = text.startsWith("/*")
                || CommentsOfTools.toolThatReads(text) != null
                || column == 0 && CommentsOfTheLanguage.isDirective(text);
        return isAlone ? "line " + line : isMarkdown(text) ? "///" : "//";
    }

    static boolean isMarkdown(String text) {
        return text.startsWith("///") && !text.startsWith("////");
    }

    /** The comment that holds the offset, or null. */
    static WholeComment at(int offset, List<WholeComment> comments) {
        return comments.stream()
                .filter(comment -> comment.start <= offset && offset < comment.end)
                .findFirst()
                .orElse(null);
    }

    boolean isBlock() {
        return text.startsWith("/*");
    }
}
