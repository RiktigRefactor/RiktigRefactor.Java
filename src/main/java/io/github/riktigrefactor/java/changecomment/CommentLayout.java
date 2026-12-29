package io.github.riktigrefactor.java.changecomment;

import java.util.ArrayList;
import java.util.List;

/** What the file has in place of the old comment. */
final class CommentLayout {
    private CommentLayout() {}

    record Span(int start, int end) {}

    /** The new text with its further lines in the column of the old comment, and with the line breaks of the file. */
    static String forNewText(String newText, SourceLines lines, WholeComment old) {
        List<String> given = newText.strip().lines().toList();
        List<String> further = withoutCommonIndentation(given.subList(1, given.size()));
        boolean hasStars = given.getFirst().startsWith("/*")
                && further.stream().allMatch(line -> line.isEmpty() || line.startsWith("*"));
        String indentation = indentationTo(lines, old) + (hasStars ? " " : "");
        StringBuilder result = new StringBuilder(given.getFirst());
        for (String line : further) {
            result.append(lines.breakOf(old.firstLine()))
                    .append(line.isEmpty() ? "" : indentation)
                    .append(line);
        }
        return result.toString();
    }

    /** What a new comment replaces: a line comment goes on to the end of its line. */
    static Span spanToReplace(SourceLines lines, WholeComment old) {
        return new Span(
                old.start(),
                old.isBlock() ? old.end() : lines.get(old.lastLine()).end());
    }

    /** What is deleted with the comment. */
    static Span spanToDelete(SourceLines lines, WholeComment comment) {
        String text = lines.text();
        int lineStart = lines.get(comment.firstLine()).start();
        int lineEnd = lines.get(comment.lastLine()).end();
        boolean isFirstOnLine = lines.isBlank(lineStart, comment.start());
        boolean hasCodeAfter = !lines.isBlank(comment.end(), lineEnd);
        if (isFirstOnLine && !hasCodeAfter) {
            return linesToDelete(lines, comment);
        }
        int before = comment.start();
        while (before > lineStart && Character.isWhitespace(text.charAt(before - 1))) {
            before--;
        }
        if (!hasCodeAfter) {
            return new Span(before, lineEnd);
        }
        int after = comment.end();
        while (Character.isWhitespace(text.charAt(after))) {
            after++;
        }
        if (isFirstOnLine) {
            return new Span(comment.start(), after);
        }
        boolean needsNoSpace = "([".indexOf(text.charAt(before - 1)) >= 0 || ")];,".indexOf(text.charAt(after)) >= 0;
        if (needsNoSpace) {
            return new Span(before, after);
        }
        // Whitespace on one side only stays.
        return new Span(after > comment.end() ? before : comment.start(), comment.end());
    }

    /**
     * The lines of the comment, and the smaller of the groups of blank lines before and after it, or both at the start or
     * the end of the file.
     */
    private static Span linesToDelete(SourceLines lines, WholeComment comment) {
        int first = comment.firstLine();
        int last = comment.lastLine();
        while (first > 0 && lines.isBlank(first - 1)) {
            first--;
        }
        while (last < lines.last() && lines.isBlank(last + 1)) {
            last++;
        }
        if (first > 0 && last < lines.last()) {
            if (last - comment.lastLine() >= comment.firstLine() - first) {
                last = comment.lastLine();
            } else {
                first = comment.firstLine();
            }
        }
        return new Span(lines.get(first).start(), lines.get(last).next());
    }

    private static List<String> withoutCommonIndentation(List<String> lines) {
        String common = null;
        for (String line : lines) {
            if (!line.isBlank()) {
                String indentation =
                        line.substring(0, line.length() - line.stripLeading().length());
                common = common == null ? indentation : commonStart(common, indentation);
            }
        }
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            result.add(line.isBlank() ? "" : line.substring(common.length()));
        }
        return result;
    }

    private static String commonStart(String a, String b) {
        int length = 0;
        while (length < Math.min(a.length(), b.length()) && a.charAt(length) == b.charAt(length)) {
            length++;
        }
        return a.substring(0, length);
    }

    /** As wide as what is before the comment on its line, with a space for each character that is not whitespace. */
    private static String indentationTo(SourceLines lines, WholeComment comment) {
        StringBuilder indentation = new StringBuilder();
        lines.text()
                .substring(lines.get(comment.firstLine()).start(), comment.start())
                .codePoints()
                .forEach(c -> indentation.appendCodePoint(Character.isWhitespace(c) ? c : ' '));
        return indentation.toString();
    }
}
