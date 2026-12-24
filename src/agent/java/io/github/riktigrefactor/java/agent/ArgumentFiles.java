package io.github.riktigrefactor.java.agent;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** Reads the {@code @files} of a javac command line, which are often gone when the build ends. */
final class ArgumentFiles {
    private ArgumentFiles() {}

    static List<String> expand(String[] arguments) throws IOException {
        List<String> expanded = new ArrayList<>();
        for (String argument : arguments) {
            if (argument.startsWith("@@")) {
                expanded.add(argument.substring(1));
            } else if (argument.length() > 1 && argument.charAt(0) == '@') {
                byte[] bytes = Files.readAllBytes(Paths.get(argument.substring(1)));
                expanded.addAll(split(new String(bytes, Charset.defaultCharset())));
            } else {
                expanded.add(argument);
            }
        }
        return expanded;
    }

    /** By the rules of the javac command: quotes group, a backslash escapes inside them, and # starts a comment. */
    static List<String> split(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean isInWord = false;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\' && i + 1 < text.length()) {
                    i++;
                    char escaped = text.charAt(i);
                    if (escaped == '\r' || escaped == '\n') {
                        while (i + 1 < text.length() && Character.isWhitespace(text.charAt(i + 1))) {
                            i++;
                        }
                    } else {
                        word.append(unescaped(escaped));
                    }
                } else if (c == quote) {
                    quote = 0;
                } else {
                    word.append(c);
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
                isInWord = true;
            } else if (Character.isWhitespace(c)) {
                if (isInWord) {
                    words.add(word.toString());
                    word.setLength(0);
                    isInWord = false;
                }
            } else if (c == '#' && !isInWord) {
                while (i + 1 < text.length() && text.charAt(i + 1) != '\n' && text.charAt(i + 1) != '\r') {
                    i++;
                }
            } else {
                word.append(c);
                isInWord = true;
            }
        }
        if (isInWord) {
            words.add(word.toString());
        }
        return words;
    }

    private static char unescaped(char c) {
        switch (c) {
            case 'n':
                return '\n';
            case 't':
                return '\t';
            case 'r':
                return '\r';
            case 'f':
                return '\f';
            default:
                return c;
        }
    }
}
