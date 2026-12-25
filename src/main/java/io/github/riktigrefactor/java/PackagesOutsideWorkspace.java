package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.build.EnclosingProject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Tells whether a package has .java files around the workspace but not in it. Around it is its git repository, else the
 * nearest build that it is in, else the {@code src} directory that it is below. Nothing is read until asked.
 */
final class PackagesOutsideWorkspace implements Predicate<String> {
    private final Path workspaceRoot;
    private final Map<String, Boolean> answers = new HashMap<>();

    PackagesOutsideWorkspace(Path workspaceRoot) {
        this.workspaceRoot = workspaceRoot;
    }

    @Override
    public boolean test(String packageName) {
        return answers.computeIfAbsent(packageName, this::search);
    }

    private boolean search(String packageName) {
        try {
            Path workspace = workspaceRoot.toRealPath();
            Path around = around(workspace);
            if (around == null) {
                return false;
            }
            boolean[] found = new boolean[1];
            Files.walkFileTree(around, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path visited, BasicFileAttributes attributes) {
                    boolean isSkipped = visited.equals(workspace)
                            || !visited.equals(around) && Workspace.isNotOfTheProgram(visited);
                    return isSkipped ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    String name = file.getFileName().toString();
                    if (name.endsWith(".java")
                            && !"module-info.java".equals(name)
                            && attributes.isRegularFile()
                            && packageName.equals(String.join(
                                    ".",
                                    Workspace.packageOf(
                                            new String(Files.readAllBytes(file), StandardCharsets.UTF_8))))) {
                        found[0] = true;
                        return FileVisitResult.TERMINATE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException failure) {
                    return FileVisitResult.CONTINUE;
                }
            });
            return found[0];
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path around(Path workspace) {
        for (Path place = workspace; place != null; place = place.getParent()) {
            if (Files.exists(place.resolve(".git"))) {
                return place;
            }
        }
        Path build = EnclosingProject.around(workspace);
        if (build != null) {
            return build;
        }
        for (Path place = workspace; place != null; place = place.getParent()) {
            if (place.endsWith("src")) {
                return place;
            }
        }
        return null;
    }
}
