package io.github.riktigrefactor.java.cases;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** A test case directory: case.json, input/ (with selection markers) and, unless a refusal is expected, expected/. */
record Case(
        Path directory,
        String refactoring,
        JsonNode options,
        List<String> spec,
        String refuse,
        boolean naiveShouldFail,
        List<String> warnings,
        Map<String, String> input,
        String markedFile,
        int selectionStart,
        int selectionEnd,
        Location keep,
        List<Range> additionalOccurrences) {

    static final String CURSOR = "/*|*/";
    static final String KEEP_CURSOR = "/*keep:|*/";
    static final String RANGE_START = "/*[*/";
    static final String RANGE_END = "/*]*/";
    static final Pattern ADDITIONAL =
            Pattern.compile("/\\*additionalOccurrences:\\[\\*/(.*?)/\\*additionalOccurrences:]\\*/");

    /** A further location of the request, given by a labeled marker. */
    record Location(String file, int offset) {}

    /** One of the {@code additionalOccurrences}, given by a pair of labeled markers. */
    record Range(String file, int start, int end) {}

    static Case load(Path casesRoot, Path directory) {
        try {
            JsonNode json =
                    new ObjectMapper().readTree(directory.resolve("case.json").toFile());
            String refactoring = casesRoot.relativize(directory).getName(0).toString();
            List<String> warnings = new ArrayList<>();
            json.path("warnings").forEach(w -> warnings.add(w.asString()));
            List<String> spec = new ArrayList<>();
            json.path("spec").forEach(s -> spec.add(s.asString()));
            Map<String, String> input = readFiles(directory.resolve("input"));
            Location keep = null;
            for (var entry : input.entrySet()) {
                String text = entry.getValue();
                if (text.contains(KEEP_CURSOR)) {
                    // The offset in the text without any marker.
                    int offset = text.substring(0, text.indexOf(KEEP_CURSOR))
                            .replace(CURSOR, "")
                            .length();
                    keep = new Location(entry.getKey(), offset);
                    entry.setValue(text.replace(KEEP_CURSOR, ""));
                }
            }
            List<Range> additional = new ArrayList<>();
            for (var entry : input.entrySet()) {
                String text = entry.getValue();
                for (Matcher marker = ADDITIONAL.matcher(text); marker.find(); marker = ADDITIONAL.matcher(text)) {
                    int at = withoutMainMarkers(text.substring(0, marker.start()))
                            .length();
                    int length = withoutMainMarkers(marker.group(1)).length();
                    additional.add(new Range(entry.getKey(), at, at + length));
                    text = text.substring(0, marker.start()) + marker.group(1) + text.substring(marker.end());
                }
                entry.setValue(text);
            }
            String markedFile = null;
            int start = -1;
            int end = -1;
            for (var entry : input.entrySet()) {
                String text = entry.getValue();
                if (!text.contains(CURSOR) && !text.contains(RANGE_START)) {
                    continue;
                }
                if (markedFile != null) {
                    throw new IllegalStateException("More than one file has a selection marker in " + directory);
                }
                markedFile = entry.getKey();
                if (text.contains(CURSOR)) {
                    start = text.indexOf(CURSOR);
                    end = start;
                    entry.setValue(text.replace(CURSOR, ""));
                } else {
                    start = text.indexOf(RANGE_START);
                    String withoutStart = text.replace(RANGE_START, "");
                    end = withoutStart.indexOf(RANGE_END);
                    entry.setValue(withoutStart.replace(RANGE_END, ""));
                }
            }
            if (markedFile == null) {
                throw new IllegalStateException("No selection marker in " + directory);
            }
            return new Case(
                    directory,
                    refactoring,
                    json.path("options"),
                    spec,
                    json.path("refuse").asString(null),
                    json.path("naiveShouldFail").asBoolean(false),
                    warnings,
                    input,
                    markedFile,
                    start,
                    end,
                    keep,
                    additional);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String withoutMainMarkers(String text) {
        return text.replace(CURSOR, "").replace(RANGE_START, "").replace(RANGE_END, "");
    }

    static Map<String, String> readFiles(Path root) throws IOException {
        Map<String, String> files = new TreeMap<>();
        if (!Files.isDirectory(root)) {
            return files;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                files.put(
                        root.relativize(path).toString().replace('\\', '/'),
                        Files.readString(path, StandardCharsets.UTF_8));
            }
        }
        return files;
    }
}
