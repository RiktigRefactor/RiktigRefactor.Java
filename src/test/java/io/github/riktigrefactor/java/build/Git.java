package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Runs git in the repositories that tests make. */
final class Git {
    private Git() {}

    static String run(Path directory, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        ProcessBuilder builder =
                new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true);
        builder.environment().put("GIT_OPTIONAL_LOCKS", "0");
        Process process = builder.start();
        process.getOutputStream().close();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.onExit().join().exitValue(), () -> command + "\n" + output);
        return output;
    }

    /** Makes a repository of the files in a directory, with one commit and a tag. */
    static void initialize(Path directory, String... options) throws IOException {
        List<String> arguments = new ArrayList<>(List.of("init", "--quiet", "--initial-branch=trunk"));
        arguments.addAll(List.of(options));
        run(directory, arguments.toArray(String[]::new));
        nameTheAuthor(directory);
        run(directory, "add", "--all");
        run(directory, "commit", "--quiet", "--message=First");
        run(directory, "tag", "v1");
    }

    static void nameTheAuthor(Path directory) throws IOException {
        run(directory, "config", "user.name", "Tester");
        run(directory, "config", "user.email", "tester@example.com");
        run(directory, "config", "commit.gpgSign", "false");
    }

    /** What every file below a directory holds. */
    static Map<String, String> contents(Path directory) throws IOException {
        Map<String, String> contents = new TreeMap<>();
        try (var files = Files.walk(directory)) {
            for (Path file : files.toList()) {
                contents.put(
                        directory.relativize(file).toString(),
                        Files.isRegularFile(file)
                                ? Base64.getEncoder().encodeToString(Files.readAllBytes(file))
                                : "directory");
            }
        }
        return contents;
    }
}
