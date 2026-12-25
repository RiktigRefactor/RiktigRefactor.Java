package io.github.riktigrefactor.java.commit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * What one git command did.
 *
 * @param output what git printed: on failure, everything
 */
record Git(boolean succeeded, String output) {
    static Git run(Path directory, String... arguments) {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        try {
            // Into files, not pipes: a process that a hook leaves running keeps a pipe open, and reading it would
            // wait for that process.
            Path output = Files.createTempFile("riktig-java", ".out");
            Path errors = Files.createTempFile("riktig-java", ".err");
            try {
                Process process = new ProcessBuilder(command)
                        .directory(directory.toFile())
                        .redirectOutput(output.toFile())
                        .redirectError(errors.toFile())
                        .start();
                // Nobody is there to answer a question.
                process.getOutputStream().close();
                try {
                    process.waitFor();
                } finally {
                    // Only when the wait was interrupted.
                    process.destroy();
                }
                if (process.waitFor() == 0) {
                    return new Git(true, textOf(output));
                }
                return new Git(false, textOf(output) + textOf(errors));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new Git(false, "git was interrupted");
            } finally {
                Stream.of(output, errors).forEach(file -> file.toFile().delete());
            }
        } catch (IOException e) {
            return new Git(false, e.getMessage());
        }
    }

    /** The entries of output that {@code -z} separates with NUL characters. */
    List<String> entries() {
        return Stream.of(output.split("\0")).filter(entry -> !entry.isEmpty()).toList();
    }

    /** A hook may print anything, so bytes that are not UTF-8 are replaced. */
    private static String textOf(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
