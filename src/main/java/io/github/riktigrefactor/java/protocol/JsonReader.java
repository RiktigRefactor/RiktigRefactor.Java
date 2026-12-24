package io.github.riktigrefactor.java.protocol;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Reads a JSON document into Maps, Lists, Strings, BigDecimals, Booleans and nulls, so the tool needs no JSON
 * library. Anything that is not exactly one JSON document is an {@link IllegalArgumentException}.
 */
public final class JsonReader {
    private static final int DEEPEST_NESTING = 100;
    private static final Pattern NUMBER = Pattern.compile("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?");

    private final String text;
    private int next;

    private JsonReader(String text) {
        this.text = text;
    }

    public static Object read(String text) {
        JsonReader reader = new JsonReader(text);
        Object value = reader.value(0);
        reader.skipWhitespace();
        if (reader.next < text.length()) {
            throw reader.malformed();
        }
        return value;
    }

    private Object value(int depth) {
        if (depth > DEEPEST_NESTING) {
            throw new IllegalArgumentException("JSON is nested too deeply");
        }
        skipWhitespace();
        if (next >= text.length()) {
            throw malformed();
        }
        return switch (text.charAt(next)) {
            case '{' -> object(depth);
            case '[' -> array(depth);
            case '"' -> string();
            case 't' -> word("true", true);
            case 'f' -> word("false", false);
            case 'n' -> word("null", null);
            default -> number();
        };
    }

    private Map<String, Object> object(int depth) {
        Map<String, Object> object = new LinkedHashMap<>();
        next++;
        skipWhitespace();
        if (take('}')) {
            return object;
        }
        do {
            skipWhitespace();
            if (next >= text.length() || text.charAt(next) != '"') {
                throw malformed();
            }
            String key = string();
            skipWhitespace();
            expect(':');
            if (object.containsKey(key)) {
                throw new IllegalArgumentException("JSON object has the key " + key + " twice");
            }
            object.put(key, value(depth + 1));
            skipWhitespace();
        } while (take(','));
        expect('}');
        return object;
    }

    private List<Object> array(int depth) {
        List<Object> array = new ArrayList<>();
        next++;
        skipWhitespace();
        if (take(']')) {
            return array;
        }
        do {
            array.add(value(depth + 1));
            skipWhitespace();
        } while (take(','));
        expect(']');
        return array;
    }

    private String string() {
        StringBuilder string = new StringBuilder();
        next++;
        while (next < text.length()) {
            char c = text.charAt(next++);
            if (c == '"') {
                return string.toString();
            }
            if (c < 0x20) {
                throw malformed();
            }
            if (c != '\\') {
                string.append(c);
                continue;
            }
            if (next >= text.length()) {
                throw malformed();
            }
            char escaped = text.charAt(next++);
            switch (escaped) {
                case '"', '\\', '/' -> string.append(escaped);
                case 'b' -> string.append('\b');
                case 'f' -> string.append('\f');
                case 'n' -> string.append('\n');
                case 'r' -> string.append('\r');
                case 't' -> string.append('\t');
                case 'u' -> string.append(hexCharacter());
                default -> throw malformed();
            }
        }
        throw malformed();
    }

    private char hexCharacter() {
        if (next + 4 > text.length()) {
            throw malformed();
        }
        int code = 0;
        for (int i = 0; i < 4; i++) {
            int digit = Character.digit(text.charAt(next++), 16);
            if (digit < 0) {
                throw malformed();
            }
            code = code * 16 + digit;
        }
        return (char) code;
    }

    private Object word(String word, Object value) {
        if (!text.startsWith(word, next)) {
            throw malformed();
        }
        next += word.length();
        return value;
    }

    private BigDecimal number() {
        var matcher = NUMBER.matcher(text).region(next, text.length());
        if (!matcher.lookingAt()) {
            throw malformed();
        }
        next = matcher.end();
        return new BigDecimal(matcher.group());
    }

    private void skipWhitespace() {
        while (next < text.length() && " \t\r\n".indexOf(text.charAt(next)) >= 0) {
            next++;
        }
    }

    private boolean take(char c) {
        if (next < text.length() && text.charAt(next) == c) {
            next++;
            return true;
        }
        return false;
    }

    private void expect(char c) {
        if (!take(c)) {
            throw malformed();
        }
    }

    private IllegalArgumentException malformed() {
        return new IllegalArgumentException("Not JSON at character " + (next + 1));
    }
}
