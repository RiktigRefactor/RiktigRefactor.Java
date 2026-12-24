package io.github.riktigrefactor.java.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The comments of Java source text. */
public final class Comments {
    private static final Pattern COMMENT = Pattern.compile("//[^\\r\\n]*|/\\*.*?\\*/", Pattern.DOTALL);

    private Comments() {}

    /** A comment's range [start, end) in the text, and its text with each line stripped of indentation. */
    public record Comment(int start, int end, String text) {}

    public static List<Comment> in(String source) {
        List<Comment> comments = new ArrayList<>();
        int gapStart = 0;
        List<Token> tokens = Lexer.tokenize(source);
        for (int i = 0; i <= tokens.size(); i++) {
            int gapEnd = i < tokens.size() ? tokens.get(i).start() : source.length();
            // Between two tokens there is only whitespace and comments.
            var matcher = COMMENT.matcher(source).region(gapStart, gapEnd);
            while (matcher.find()) {
                StringBuilder text = new StringBuilder();
                matcher.group()
                        .lines()
                        .forEach(line -> text.append(line.strip()).append('\n'));
                comments.add(new Comment(matcher.start(), matcher.end(), text.toString()));
            }
            if (i < tokens.size()) {
                gapStart = tokens.get(i).end();
            }
        }
        return comments;
    }
}
