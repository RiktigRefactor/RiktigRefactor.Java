package io.github.riktigrefactor.java.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits Java source into tokens, skipping whitespace and comments. Used only to find the exact position of a name
 * inside a tree whose extent the compiler reports; all meaning comes from the compiler.
 */
public final class Lexer {
    private static final Pattern UNICODE_ESCAPE = Pattern.compile("(?<!\\\\)(?:\\\\\\\\)*\\\\u+[0-9a-fA-F]{4}");
    private static final String CAN_END_A_LITERAL_OR_COMMENT = "\"'\\*/\r\n";

    /** One without four hexadecimal digits, which the compiler reports also in a comment. */
    private static final Pattern INVALID_UNICODE_ESCAPE =
            Pattern.compile("(?<!\\\\)(?:\\\\\\\\)*\\\\u+(?!u|[0-9a-fA-F]{4})");

    private Lexer() {}

    public static boolean hasInvalidUnicodeEscape(String text) {
        return INVALID_UNICODE_ESCAPE.matcher(text).find();
    }

    /** The text as the compiler reads it. */
    public static String withoutUnicodeEscapes(String text) {
        return UNICODE_ESCAPE.matcher(text).replaceAll(match -> {
            String found = match.group();
            String character = String.valueOf((char) Integer.parseInt(found.substring(found.length() - 4), 16));
            return Matcher.quoteReplacement(found.substring(0, found.indexOf("\\u")) + character);
        });
    }

    /**
     * The first Unicode escape that could make these tokens differ from the compiler's, or -1. An escape inside a
     * literal or a comment can't, unless it stands for a character that could end the literal or comment.
     */
    public static int firstUnsupportedUnicodeEscape(String text) {
        var matcher = UNICODE_ESCAPE.matcher(text);
        if (!matcher.find()) {
            return -1;
        }
        List<Token> tokens = tokenize(text);
        int next = 0;
        do {
            int escape = text.indexOf("\\u", matcher.start());
            char character = (char) Integer.parseInt(text.substring(matcher.end() - 4, matcher.end()), 16);
            while (next < tokens.size() && tokens.get(next).end() <= escape) {
                next++;
            }
            boolean isInComment =
                    next == tokens.size() || escape < tokens.get(next).start();
            boolean isInLiteral = !isInComment && tokens.get(next).kind() == Token.Kind.LITERAL;
            if (!(isInComment || isInLiteral) || CAN_END_A_LITERAL_OR_COMMENT.indexOf(character) >= 0) {
                return escape;
            }
        } while (matcher.find());
        return -1;
    }

    private static boolean endsWithExponentMarker(String numberSoFar) {
        char last = numberSoFar.charAt(numberSoFar.length() - 1);
        boolean hexadecimal = numberSoFar.startsWith("0x") || numberSoFar.startsWith("0X");
        return hexadecimal ? (last == 'p' || last == 'P') : (last == 'e' || last == 'E');
    }

    public static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (text.startsWith("//", i)) {
                while (i < n && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                    i++;
                }
            } else if (text.startsWith("/*", i)) {
                int close = text.indexOf("*/", i + 2);
                i = close < 0 ? n : close + 2;
            } else if (text.startsWith("\"\"\"", i)) {
                int start = i;
                i += 3;
                while (i < n && !text.startsWith("\"\"\"", i)) {
                    i += text.charAt(i) == '\\' ? 2 : 1;
                }
                i = Math.min(n, i + 3);
                tokens.add(new Token(Token.Kind.LITERAL, start, i, text.substring(start, i)));
            } else if (c == '"' || c == '\'') {
                int start = i;
                i++;
                while (i < n && text.charAt(i) != c && text.charAt(i) != '\n') {
                    i += text.charAt(i) == '\\' ? 2 : 1;
                }
                i = Math.min(n, i + 1);
                tokens.add(new Token(Token.Kind.LITERAL, start, i, text.substring(start, i)));
            } else if (Character.isDigit(c) || (c == '.' && i + 1 < n && Character.isDigit(text.charAt(i + 1)))) {
                int start = i;
                i++;
                while (i < n) {
                    char d = text.charAt(i);
                    if (Character.isLetterOrDigit(d) || d == '_' || d == '.') {
                        i++;
                    } else if ((d == '+' || d == '-') && endsWithExponentMarker(text.substring(start, i))) {
                        i++;
                    } else {
                        break;
                    }
                }
                tokens.add(new Token(Token.Kind.LITERAL, start, i, text.substring(start, i)));
            } else if (Character.isJavaIdentifierStart(text.codePointAt(i))) {
                int start = i;
                i += Character.charCount(text.codePointAt(i));
                while (i < n && Character.isJavaIdentifierPart(text.codePointAt(i))) {
                    i += Character.charCount(text.codePointAt(i));
                }
                tokens.add(new Token(Token.Kind.IDENTIFIER, start, i, text.substring(start, i)));
            } else {
                tokens.add(new Token(Token.Kind.OPERATOR, i, i + 1, String.valueOf(c)));
                i++;
            }
        }
        return tokens;
    }
}
