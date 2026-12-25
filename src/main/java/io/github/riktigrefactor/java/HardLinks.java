package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.analysis.TextEdit;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Files with several names on disk: writing one changes the code under each name, which other projects can use. */
final class HardLinks {
    private HardLinks() {}

    /** The outcome, or a refusal of it when it edits such a file. */
    static Outcome check(Path root, Outcome.Success success) throws IOException {
        for (String file : TextEdit.byFile(success.edits()).keySet()) {
            Path path = root.resolve(file);
            if (Files.isRegularFile(path) && hasSeveralNames(path)) {
                return Outcome.refuse(
                        RefusalCodes.SEVERAL_FILE_NAMES,
                        "The change would edit this file, which has several names on disk (hard links), so the code"
                                + " would change under each of them, and the tool can't check that.",
                        file,
                        0,
                        0,
                        "Replace the file with a copy of itself, which has one name, if the others need not change.");
            }
        }
        return success;
    }

    private static boolean hasSeveralNames(Path file) throws IOException {
        if (file.getFileSystem().supportedFileAttributeViews().contains("unix")) {
            return ((Number) Files.getAttribute(file, "unix:nlink")).longValue() > 1;
        }
        return System.getProperty("os.name").startsWith("Windows")
                && namesOnWindows(file).size() > 1;
    }

    /** Java has no way to ask Windows. A file system without hard links gives an error, and has one name. */
    private static List<String> namesOnWindows(Path file) throws IOException {
        Path real = file.toRealPath(LinkOption.NOFOLLOW_LINKS);
        Process process = new ProcessBuilder("fsutil", "hardlink", "list", real.toString())
                .redirectErrorStream(true)
                .start();
        process.getOutputStream().close();
        List<String> names = new String(process.getInputStream().readAllBytes(), Charset.defaultCharset())
                .lines()
                .filter(line -> !line.isBlank())
                .toList();
        try {
            return process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0 ? names : List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while looking for the names of " + file, e);
        }
    }
}
