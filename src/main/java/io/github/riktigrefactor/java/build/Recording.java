package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.agent.Recorder;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the build asked the JDK's compiler to do once, as {@link Recorder} wrote it.
 *
 * @param javaVersion the version of the Java that compiled, such as {@code 21} or {@code 1.8}
 * @param directory the directory that relative paths start at
 * @param locations paths that were set apart from the arguments, by the name of the location
 */
record Recording(
        long time,
        Path javaHome,
        String javaVersion,
        Path directory,
        String defaultEncoding,
        List<String> arguments,
        Map<String, List<String>> locations,
        List<String> files) {

    /** Every compilation, in the order in which they started: what one needs was compiled before it. */
    static List<Recording> readAll(Path recordings) throws IOException {
        List<Recording> all = new ArrayList<>();
        try (var files = Files.newDirectoryStream(recordings, "*" + Recorder.EXTENSION)) {
            for (Path file : files) {
                all.add(read(file));
            }
        }
        all.sort(Comparator.comparingLong(Recording::time));
        return all;
    }

    /** What the build tool looked up, as lines that start with {@link Recorder#READ} or another word of it. */
    static Set<String> lookups(Path recordings) throws IOException {
        Set<String> lines = new TreeSet<>();
        try (var files = Files.newDirectoryStream(recordings, "*" + Recorder.LOOKUPS_EXTENSION)) {
            for (Path file : files) {
                lines.addAll(Files.readAllLines(file));
            }
        }
        return lines;
    }

    /** What the recorder could not write, or null. */
    static String failure(Path recordings) throws IOException {
        try (var files = Files.newDirectoryStream(recordings, "*" + Recorder.FAILURE_EXTENSION)) {
            for (Path file : files) {
                return Files.readString(file);
            }
        }
        return null;
    }

    private static Recording read(Path file) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            long time = in.readLong();
            Path javaHome = Path.of(readText(in));
            String javaVersion = readText(in);
            Path directory = Path.of(readText(in));
            String encoding = readText(in);
            List<String> arguments = readTexts(in);
            Map<String, List<String>> locations = new LinkedHashMap<>();
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                List<String> location = readTexts(in);
                locations.put(location.getFirst(), location.subList(1, location.size()));
            }
            return new Recording(time, javaHome, javaVersion, directory, encoding, arguments, locations, readTexts(in));
        }
    }

    private static List<String> readTexts(DataInputStream in) throws IOException {
        List<String> texts = new ArrayList<>();
        int count = in.readInt();
        for (int i = 0; i < count; i++) {
            texts.add(readText(in));
        }
        return texts;
    }

    private static String readText(DataInputStream in) throws IOException {
        return new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8);
    }
}
