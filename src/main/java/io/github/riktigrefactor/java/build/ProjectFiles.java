package io.github.riktigrefactor.java.build;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * The files that a build starts from: everything under the project's directory except version control's data and what
 * earlier builds wrote. The build runs in a copy of them, so that it does not change the project.
 */
final class ProjectFiles {
    private static final Set<String> OUTPUT_DIRECTORIES = Set.of("target", "build", "out", "bin");
    /** What Maven, Gradle and IDEs write into such a directory. A project can also keep its own files in one. */
    private static final Set<String> CONTENTS_OF_OUTPUT = Set.of(
            "classes",
            "test-classes",
            "generated",
            "generated-sources",
            "generated-test-sources",
            "maven-status",
            "maven-archiver",
            "surefire-reports",
            "kotlin",
            "libs",
            "reports",
            "resources",
            "test-results",
            "tmp",
            "production",
            "test",
            "main",
            "default");

    private static final Set<String> NOT_READ_BY_A_BUILD =
            Set.of(".git", ".gradle", ".idea", ".vscode", ".settings", ".hg", ".svn", "node_modules", ".kotlin");

    private static final Pattern VERSION_THAT_CAN_MOVE = Pattern.compile(
            "latest\\.(release|integration|milestone)|:[\\w.-]*\\+['\"]|\\bchanging\\s*=\\s*true|isChanging\\s*=\\s*true"
                    // Not in the rules of an enforcer, which only check versions.
                    + "|(?s:<(?:dependency|parent|plugin|extension|path)>(?:(?!</?(?:dependency|parent|plugin"
                    + "|extension|path|configuration)>).){0,2000}?<version>\\s*(?:LATEST|RELEASE|[\\[(]))"
                    + "|<[\\w.-]+[.-]version>\\s*(?:LATEST|RELEASE|[\\[(])|['\":][\\[(][\\d.]+\\s*,|version(\\.ref)?\\s*=\\s*\"[\\d.]*\\+\"");

    final Path directory;
    /** Relative to the directory. */
    final Set<Path> files = new TreeSet<>();

    private ProjectFiles(Path directory) {
        this.directory = directory;
    }

    static ProjectFiles in(Path directory) throws IOException {
        ProjectFiles result = new ProjectFiles(directory);
        List<Path> skipped = new ArrayList<>();
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path visited, BasicFileAttributes attributes) {
                if (visited.equals(directory)) {
                    return FileVisitResult.CONTINUE;
                }
                if (NOT_READ_BY_A_BUILD.contains(visited.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                if (isOutput(visited)) {
                    skipped.add(visited);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                boolean isData = attributes.isRegularFile() || attributes.isSymbolicLink();
                if (isData && !NOT_READ_BY_A_BUILD.contains(file.getFileName().toString())) {
                    result.files.add(directory.relativize(file));
                }
                return FileVisitResult.CONTINUE;
            }
        });
        if (!skipped.isEmpty() && Files.exists(directory.resolve(".git"))) {
            result.addTrackedFilesIn(skipped);
        }
        return result;
    }

    static boolean isOutput(Path directory) {
        if (!OUTPUT_DIRECTORIES.contains(directory.getFileName().toString())
                || !BuildTool.hasABuildFile(directory.getParent())
                || BuildTool.hasABuildFile(directory)) {
            return false;
        }
        String[] names = directory.toFile().list();
        return names != null && (names.length == 0 || Set.of(names).stream().anyMatch(CONTENTS_OF_OUTPUT::contains));
    }

    /** A project can keep files of its own next to what its build writes. */
    private void addTrackedFilesIn(List<Path> directories) throws IOException {
        List<String> command = new ArrayList<>(List.of("git", "ls-files", "-z", "--"));
        directories.forEach(skipped -> command.add(directory.relativize(skipped).toString()));
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(directory.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().put("GIT_OPTIONAL_LOCKS", "0");
        Process git;
        try {
            git = builder.start();
        } catch (IOException noGit) {
            return;
        }
        git.getOutputStream().close();
        String listed = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        for (String name : listed.split("\0")) {
            if (!name.isEmpty() && Files.isRegularFile(directory.resolve(name))) {
                files.add(Path.of(name));
            }
        }
    }

    /** Copies the files, with git data of their own, so that the build finds a commit but can't change the project's. */
    void copyTo(Path copy) throws IOException {
        Files.createDirectories(copy);
        List<Path> links = new ArrayList<>();
        for (Path file : files) {
            Path from = directory.resolve(file);
            Path to = copy.resolve(file);
            Files.createDirectories(to.getParent());
            if (Files.isSymbolicLink(from)) {
                links.add(file);
            } else {
                Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
            }
        }
        // Windows makes a link to a directory only when the directory is already there.
        for (Path link : links) {
            copyLink(directory.resolve(link), copy.resolve(link), copy);
        }
        GitData.copy(directory, copy);
    }

    /** A link that leads into the project must lead into the copy, or the build could write to the project by it. */
    private void copyLink(Path from, Path to, Path copy) throws IOException {
        Path target = Files.readSymbolicLink(from);
        Path named = from.resolveSibling(target).normalize();
        boolean exists = Files.exists(from);
        Path project = directory.toRealPath();
        Path actual = exists ? from.toRealPath() : named;
        boolean staysInside = named.startsWith(directory)
                && from.getParent().relativize(named).equals(target.normalize());
        if (staysInside && (!exists || actual.startsWith(project))) {
            Files.createSymbolicLink(to, target);
        } else if (Files.isRegularFile(from)) {
            Files.copy(from, to);
        } else if (exists && actual.startsWith(project)) {
            Files.createSymbolicLink(to, to.getParent().relativize(copy.resolve(project.relativize(actual))));
        } else if (exists && !project.startsWith(actual)) {
            Files.createSymbolicLink(to, actual);
        }
    }

    Set<Path> javaFiles() {
        Set<Path> java = new TreeSet<>(files);
        java.removeIf(file -> !isJava(file));
        return java;
    }

    /**
     * What decides how the project is compiled, as far as its files tell: the names of all, and what is in those that
     * are not Java, and in module-info.java, by which build tools choose between the class path and the module path.
     */
    String hashOfInputs() throws IOException {
        MessageDigest digest = digest();
        for (Path file : files) {
            add(digest, name(file).getBytes(StandardCharsets.UTF_8));
            if (!isJava(file) || file.endsWith("module-info.java")) {
                addContent(digest, file);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    String hashOfJavaFiles() throws IOException {
        MessageDigest digest = digest();
        for (Path file : javaFiles()) {
            add(digest, name(file).getBytes(StandardCharsets.UTF_8));
            addContent(digest, file);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private void addContent(MessageDigest digest, Path file) throws IOException {
        Path path = directory.resolve(file);
        add(
                digest,
                Files.isRegularFile(path)
                        ? Files.readAllBytes(path)
                        : Files.readSymbolicLink(path).toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Whether a build file asks for a version of a library that can be another one tomorrow. */
    boolean namesAVersionThatCanMove() throws IOException {
        return someBuildFileMatches(VERSION_THAT_CAN_MOVE);
    }

    boolean someBuildFileMatches(Pattern pattern) throws IOException {
        for (Path file : files) {
            String name = file.getFileName().toString();
            boolean isBuildFile = "pom.xml".equals(name)
                    || name.endsWith(".gradle")
                    || name.endsWith(".gradle.kts")
                    || name.endsWith(".versions.toml")
                    || "gradle.properties".equals(name);
            if (isBuildFile
                    && pattern.matcher(new String(
                                    Files.readAllBytes(directory.resolve(file)), StandardCharsets.ISO_8859_1))
                            .find()) {
                return true;
            }
        }
        return false;
    }

    /** Whether a file that can configure the build has the word. */
    boolean areToldOf(String word) throws IOException {
        for (Path file : files) {
            Path path = directory.resolve(file);
            if (!isJava(file)
                    && Files.isRegularFile(path)
                    && Files.size(path) < 1_000_000
                    && new String(Files.readAllBytes(path), StandardCharsets.ISO_8859_1).contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isJava(Path file) {
        return file.toString().endsWith(".java");
    }

    private static String name(Path file) {
        return file.toString().replace('\\', '/');
    }

    static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Adds the length too, so that two lists of parts that are the same when joined do not count as equal. */
    static void add(MessageDigest digest, byte[] part) {
        digest.update(Integer.toString(part.length).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) ':');
        digest.update(part);
    }

    static void deleteRecursively(Path directory) {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    try {
                        Files.delete(file);
                    } catch (IOException e) {
                        // Windows does not delete a file that is read-only.
                        file.toFile().setWritable(true);
                        file.toFile().delete();
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path visited, IOException failure) {
                    visited.toFile().delete();
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
