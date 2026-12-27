package io.github.riktigrefactor.java.corpus;

import io.github.riktigrefactor.java.Request;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A program of the corpus and the attacks on it, in the format of docs/corpus.md.
 *
 * @param files the text of each file, with the markers of the attacks
 * @param limitations why an attack may change behavior, by its id
 */
record AttackProgram(
        String name,
        List<Attack> attacks,
        String mainClass,
        List<String> compilerOptions,
        Map<String, String> limitations,
        Map<String, String> files) {
    record Attack(String id, String refactoring, Map<String, Object> options) {}

    private static final Pattern HEADER = Pattern.compile("// (ATTACK|LIMITATION|MAIN|JAVAC) (.*)");
    private static final Pattern FILE = Pattern.compile("//// FILE (.+)");
    private static final Pattern MARKER = Pattern.compile("/\\*([@\\[\\]])(\\w+)\\*/");
    private static final String UNNAMED_FILE = "Main.java";

    static AttackProgram read(Path corpus, Path path) throws IOException {
        List<Attack> attacks = new ArrayList<>();
        String mainClass = "Main";
        List<String> compilerOptions = List.of();
        Map<String, String> limitations = new TreeMap<>();
        Map<String, StringBuilder> files = new LinkedHashMap<>();
        String file = UNNAMED_FILE;
        for (String line : Files.readString(path).split("(?<=\n)")) {
            Matcher header = HEADER.matcher(line.strip());
            Matcher start = FILE.matcher(line.strip());
            if (files.isEmpty() && header.matches()) {
                String value = header.group(2).strip();
                switch (header.group(1)) {
                    case "ATTACK" -> attacks.add(attack(value.split(" +")));
                    case "LIMITATION" -> {
                        String[] idAndReason = value.split(" ", 2);
                        limitations.put(idAndReason[0], idAndReason[1]);
                    }
                    case "MAIN" -> mainClass = value;
                    default -> compilerOptions = List.of(value.split(" +"));
                }
            } else if (start.matches()) {
                file = start.group(1);
                files.put(file, new StringBuilder());
            } else {
                files.computeIfAbsent(file, f -> new StringBuilder()).append(line);
            }
        }
        Map<String, String> texts = new LinkedHashMap<>();
        files.forEach((name, text) -> texts.put(name, text.toString()));
        String name = corpus.relativize(path).toString().replace('\\', '/').replaceAll("\\.java$", "");
        return new AttackProgram(name, attacks, mainClass, compilerOptions, limitations, texts);
    }

    private static Attack attack(String[] words) {
        Map<String, Object> options = new HashMap<>(Map.of("experimental", true));
        for (int i = 2; i < words.length; i++) {
            String option = Pattern.compile("-(\\w)")
                    .matcher(words[i].substring("--".length()))
                    .replaceAll(letter -> letter.group(1).toUpperCase(java.util.Locale.ROOT));
            boolean hasValue = i + 1 < words.length && !words[i + 1].startsWith("--");
            options.put(option, hasValue ? words[++i] : true);
        }
        return new Attack(words[0], words[1], options);
    }

    boolean hasFile(String name) {
        return files.containsKey(name);
    }

    void writeTo(Path directory) throws IOException {
        for (var file : files.entrySet()) {
            Path path = directory.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, withoutMarkers(file.getValue()));
        }
    }

    Request request(Attack attack, Path workspace) {
        for (var file : files.entrySet()) {
            Map<String, Request.Position> positions = new HashMap<>();
            Matcher marker = MARKER.matcher(file.getValue());
            while (marker.find()) {
                if (marker.group(2).equals(attack.id())) {
                    positions.put(
                            marker.group(1),
                            endOf(withoutMarkers(file.getValue().substring(0, marker.start()))));
                }
            }
            if (!positions.isEmpty()) {
                Request.Position start = positions.getOrDefault("@", positions.get("["));
                return new Request(
                        attack.refactoring(),
                        workspace.toString(),
                        new Request.Location(file.getKey(), start, positions.get("]"), null),
                        attack.options());
            }
        }
        throw new IllegalStateException(name + " has no marker for " + attack.id());
    }

    private static String withoutMarkers(String text) {
        return MARKER.matcher(text).replaceAll("");
    }

    private static Request.Position endOf(String text) {
        int line = (int) text.chars().filter(c -> c == '\n').count() + 1;
        int lineStart = text.lastIndexOf('\n') + 1;
        return new Request.Position(line, text.codePointCount(lineStart, text.length()) + 1);
    }
}
