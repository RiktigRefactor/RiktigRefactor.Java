package io.github.riktigrefactor.java.commit;

import io.github.riktigrefactor.java.Refusal;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.protocol.ProtocolResult.CommitMessage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * {@code --commit} (the specification's commit-message-generation.md, "Committing"): commits the files that a
 * refactoring edits, and nothing else. Never amends, pushes or skips hooks.
 */
public final class GitCommit {
    private static final Set<String> BUILD_OUTPUT_DIRECTORIES = Set.of("target", "build", "out");
    private static final Set<String> DOCUMENTS =
            Set.of("md", "markdown", "adoc", "rst", "txt", "png", "jpg", "jpeg", "gif", "svg", "pdf");
    private static final Set<String> OPERATIONS_IN_PROGRESS = Set.of("merge", "cherry-pick", "revert");

    private GitCommit() {}

    /**
     * Why the change must not be applied and committed, or null. Then the edited files are tracked and have no changes,
     * and neither has any other file of the repository that the check of the change may have read.
     *
     * @param workspace the workspace's directory
     * @param edited the files that the change would edit, relative to the workspace
     * @param isBuilt whether a Maven or Gradle build compiles the workspace
     * @param readsOtherFile whether the tool reads a file of this name, when there is no build
     */
    public static Refusal refusalBeforeApplying(
            Path workspace, Collection<String> edited, boolean isBuilt, Predicate<String> readsOtherFile)
            throws IOException {
        Path directory = workspace.toRealPath();
        Git location = Git.run(directory, "rev-parse", "--is-inside-work-tree", "--show-cdup");
        String[] lines = location.output().split("\n", -1);
        if (!location.succeeded() || !"true".equals(lines[0])) {
            String why = location.succeeded()
                    ? ""
                    : " git says: " + location.output().strip();
            return new Refusal(
                    RefusalCodes.NOT_A_GIT_REPOSITORY,
                    workspace + " is not in a git work tree, so --commit cannot commit." + why,
                    null,
                    0,
                    0);
        }
        Path top = directory.resolve(lines[1]).normalize();
        Git status = Git.run(
                top,
                "status",
                "--porcelain",
                "-z",
                "--no-renames",
                "--untracked-files=all",
                "--ignore-submodules=none");
        Git index = Git.run(top, "ls-files", "-v", "-z");
        // Without these, nothing shows that the files are committed.
        for (Git command : List.of(status, index)) {
            if (!command.succeeded()) {
                return uncommitted("git failed", List.of(command.output().strip()));
            }
        }
        for (String operation : OPERATIONS_IN_PROGRESS) {
            String head = operation.replace('-', '_').toUpperCase(Locale.ROOT) + "_HEAD";
            if (Git.run(top, "rev-parse", "--quiet", "--verify", head).succeeded()) {
                return new Refusal(
                        RefusalCodes.UNCOMMITTED_CHANGES,
                        "A " + operation + " is in progress, so a commit of some files would not be the refactoring"
                                + " alone.",
                        null,
                        0,
                        0,
                        "Finish or abort the " + operation + " first.");
            }
        }

        // By path, the two letters of the status.
        Map<String, String> changes = new HashMap<>();
        for (String entry : status.entries()) {
            changes.put(entry.substring(3), entry.substring(0, 2));
        }
        List<String> unmerged = changes.entrySet().stream()
                .filter(change -> change.getValue().contains("U")
                        || "AA".equals(change.getValue())
                        || "DD".equals(change.getValue()))
                .map(change -> change.getValue() + " " + change.getKey())
                .sorted()
                .toList();
        if (!unmerged.isEmpty()) {
            return uncommitted("Files have merge conflicts", unmerged);
        }
        // `H` is a file that git compares with the disk; other tags hide changes, and an untracked file has none.
        Map<String, String> tags = index.entries().stream()
                .collect(Collectors.toMap(entry -> entry.substring(2), entry -> entry.substring(0, 1), (a, b) -> a));

        List<String> notCommitted = new ArrayList<>();
        for (String file : edited) {
            String path = pathsIn(top, directory, List.of(file)).getFirst();
            if (changes.containsKey(path)) {
                notCommitted.add(changes.get(path) + " " + path);
            } else if (!"H".equals(tags.get(path))) {
                notCommitted.add(path + " (not tracked here, or git is told to overlook its changes)");
            }
        }
        if (!notCommitted.isEmpty()) {
            return uncommitted(
                    "A file that the refactoring would edit is not committed as it is on disk", notCommitted);
        }

        tags.forEach((path, tag) -> {
            boolean isAssumedUnchanged = Character.isLowerCase(tag.charAt(0));
            // A sparse checkout leaves out files that it skips.
            boolean isSkippedButThere = "S".equals(tag) && Files.exists(top.resolve(path));
            if (isAssumedUnchanged || isSkippedButThere) {
                changes.put(path, "(overlooked by git)");
            }
        });
        List<String> others = changes.entrySet().stream()
                .filter(change ->
                        mayBeRead(top, directory, change.getKey(), change.getValue(), isBuilt, readsOtherFile))
                .map(change -> change.getValue() + " " + change.getKey())
                .sorted()
                .toList();
        if (!others.isEmpty()) {
            return uncommitted(
                    "Other files that the workspace is built from are not committed, and the check of the change relied"
                            + " on them",
                    others);
        }
        return null;
    }

    /**
     * Commits the files, which are relative to the workspace, and nothing else. Returns what git said when it did not
     * make the commit, or null.
     */
    public static String commit(Path workspace, Collection<String> files, CommitMessage message) {
        // Without paths, git would commit whatever is staged.
        if (files.isEmpty()) {
            return null;
        }
        try {
            Path directory = workspace.toRealPath();
            Git location = Git.run(directory, "rev-parse", "--show-cdup");
            if (!location.succeeded()) {
                return location.output().strip();
            }
            Path top = directory.resolve(location.output().strip()).normalize();
            // In files: a command line has a limited length, and may not hold every character of a name.
            Path messageFile = Files.createTempFile("riktig-java", ".message");
            Path pathsFile = Files.createTempFile("riktig-java", ".paths");
            try {
                Files.writeString(
                        messageFile, message.subject() + "\n\n" + message.body() + "\n\n" + message.trailer() + "\n");
                // Each file as it is named: `[1].java` is not a pattern.
                Files.writeString(
                        pathsFile,
                        pathsIn(top, directory, files).stream()
                                .map(path -> ":(literal)" + path)
                                .collect(Collectors.joining("\0")));
                String paths = "--pathspec-from-file=" + pathsFile;
                for (String[] command : List.of(
                        new String[] {"add", "--update", paths, "--pathspec-file-nul"},
                        new String[] {"commit", "--file=" + messageFile, paths, "--pathspec-file-nul"})) {
                    Git done = Git.run(top, command);
                    if (!done.succeeded()) {
                        return done.output().strip();
                    }
                }
                return null;
            } finally {
                // Not deleteIfExists: a failure to delete must not be reported as a commit that was not made.
                messageFile.toFile().delete();
                pathsFile.toFile().delete();
            }
        } catch (IOException e) {
            // The files are written already, so this is a commit that was not made.
            return e.toString();
        }
    }

    /** The names by which git knows the files: where their links lead, relative to the repository. */
    private static List<String> pathsIn(Path top, Path directory, Collection<String> files) throws IOException {
        List<String> paths = new ArrayList<>();
        for (String file : files) {
            paths.add(top.relativize(directory.resolve(file).toRealPath())
                    .toString()
                    .replace('\\', '/'));
        }
        return paths;
    }

    /** Whether a changed file of the repository may be one that the tool or the build of the workspace reads. */
    private static boolean mayBeRead(
            Path top, Path directory, String path, String state, boolean isBuilt, Predicate<String> readsOtherFile) {
        Path onDisk = top.resolve(path);
        List<String> names = List.of(path.split("/"));
        if ("??".equals(state) && isBuildOutput(top, names)) {
            return false;
        }
        // A submodule, another repository, or a link to a directory.
        boolean isDirectory = Files.isDirectory(onDisk);
        if (!isBuilt) {
            if (!onDisk.startsWith(directory)) {
                return isDirectory && directory.startsWith(onDisk);
            }
            String inWorkspace = directory.relativize(onDisk).toString().replace('\\', '/');
            if (inWorkspace.startsWith(".") || inWorkspace.contains("/.")) {
                return false;
            }
            return isDirectory || readsOtherFile.test(inWorkspace);
        }
        // A build may read any file, so only what is surely not part of it is left out.
        if (names.stream().anyMatch(name -> name.startsWith(".") && !".mvn".equals(name))) {
            return false;
        }
        if (isDirectory || names.contains("src")) {
            return true;
        }
        String name = names.getLast();
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return !(DOCUMENTS.contains(extension) || "LICENSE".equals(name) || "NOTICE".equals(name));
    }

    /** Whether the file is below a directory for build output, next to a build file, or for packages of Node.js. */
    private static boolean isBuildOutput(Path top, List<String> names) {
        Path parent = top;
        for (String name : names.subList(0, names.size() - 1)) {
            Path beside = parent;
            boolean isBesideABuildFile = List.of("pom.xml", "build.gradle", "build.gradle.kts").stream()
                    .anyMatch(file -> Files.exists(beside.resolve(file)));
            if ("node_modules".equals(name) || BUILD_OUTPUT_DIRECTORIES.contains(name) && isBesideABuildFile) {
                return true;
            }
            parent = parent.resolve(name);
        }
        return false;
    }

    private static Refusal uncommitted(String what, List<String> files) {
        return new Refusal(
                RefusalCodes.UNCOMMITTED_CHANGES,
                what + ":\n" + String.join("\n", files),
                null,
                0,
                0,
                "Commit or stash those changes first.");
    }
}
