package io.github.riktigrefactor.java.build;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A git directory for the copy of a project. A build can read the commit, tags and status there, and what it adds,
 * commits or configures stays there: only the objects are those of the project's repository, which git reads from
 * other repositories but never writes there.
 */
final class GitData {
    /** Variables that say where the repository is, and so would lead git from the copy to the project. */
    private static final Set<String> VARIABLES_THAT_LOCATE = Set.of(
            "GIT_DIR",
            "GIT_WORK_TREE",
            "GIT_IMPLICIT_WORK_TREE",
            "GIT_COMMON_DIR",
            "GIT_INDEX_FILE",
            "GIT_OBJECT_DIRECTORY",
            "GIT_ALTERNATE_OBJECT_DIRECTORIES",
            "GIT_SHALLOW_FILE",
            "GIT_GRAFT_FILE",
            "GIT_CONFIG",
            "GIT_NAMESPACE",
            "GIT_PREFIX",
            "GIT_REF_STORAGE",
            "GIT_REFERENCE_BACKEND");

    /** The settings that decide what git reads. Others can hold secrets, or name programs and places to write to. */
    private static final Pattern COPIED_SETTING = Pattern.compile("(?s)core\\.(repositoryformatversion|filemode"
            + "|symlinks|ignorecase|precomposeunicode|protecthfs|protectntfs|autocrlf|eol|safecrlf|longpaths|abbrev"
            + "|quotepath|excludesfile|attributesfile|sparsecheckout|sparsecheckoutcone)"
            + "|index\\.sparse|extensions\\.(objectformat|refstorage|partialclone)"
            + "|(user|author|committer)\\.(name|email)|branch\\..*|filter\\..*"
            + "|remote\\..*\\.(url|fetch|tagopt|promisor|partialclonefilter)");

    /** Extensions of the format that change nothing in what is copied. */
    private static final Set<String> HARMLESS_EXTENSIONS = Set.of(
            "extensions.noop",
            "extensions.preciousobjects",
            "extensions.worktreeconfig",
            "extensions.relativeworktrees",
            "extensions.partialclone",
            "extensions.objectformat");

    private static final String SETTINGS_OF_THE_COPY = """
            [core]
            \tbare = false
            \tfsmonitor = false
            \tuntrackedCache = false
            \t# The copied files have the times and sizes that the index knows, but not the rest.
            \ttrustctime = false
            \tcheckStat = minimal
            [gc]
            \tauto = 0
            [maintenance]
            \tauto = false
            """;

    private static final int ATTEMPTS = 3;

    private final Path project;
    private final Path copy;
    private final Path target;

    private GitData(Path project, Path copy) {
        this.project = project;
        this.copy = copy;
        this.target = copy.resolve(".git");
    }

    /** Gives the copy git data, or none when the project's is of a kind that can't be copied for certain. */
    static void copy(Path project, Path copy) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            try {
                new GitData(project, copy).copy();
                return;
            } catch (IOException | RuntimeException changedMeanwhileOrUnreadable) {
                // Git may have packed the references while they were copied.
            }
            ProjectFiles.deleteRecursively(copy.resolve(".git"));
        }
    }

    /** Keeps git from finding the project's repository, or one around the place where the copy is. */
    static void isolate(Map<String, String> environment, Path placeOfTheCopy) {
        environment.keySet().removeIf(name -> VARIABLES_THAT_LOCATE.contains(name.toUpperCase(Locale.ROOT)));
        environment.put("GIT_CEILING_DIRECTORIES", placeOfTheCopy.toString());
    }

    private void copy() throws IOException {
        Path own = ownDirectory();
        if (own == null || !Files.isRegularFile(own.resolve("HEAD"))) {
            return;
        }
        Path commonFile = own.resolve("commondir");
        boolean isLinkedWorktree = Files.isRegularFile(commonFile);
        Path common = isLinkedWorktree
                ? own.resolve(Files.readString(commonFile).strip()).toRealPath()
                : own;

        List<String> settings = settings(common.resolve("config"));
        if (settings.contains("extensions.worktreeconfig\ntrue") && Files.exists(own.resolve("config.worktree"))) {
            settings.addAll(settings(own.resolve("config.worktree")));
        }
        for (String setting : settings) {
            String name = nameOf(setting);
            boolean hasTables = "extensions.refstorage\nreftable".equals(setting);
            if (name.startsWith("extensions.")
                    && !HARMLESS_EXTENSIONS.contains(name)
                    && !"extensions.refstorage\nfiles".equals(setting)
                    // A linked worktree has tables of its own, which only work next to the common ones.
                    && (!hasTables || isLinkedWorktree)) {
                return;
            }
        }

        for (String directory : List.of("hooks", "info", "objects/info", "objects/pack", "refs")) {
            Files.createDirectories(target.resolve(directory));
        }
        writeSettings(settings);
        writeAlternates(common.resolve("objects"));
        // The packed ones last: git moves references there.
        copyDirectory(common, "refs");
        copyDirectory(common, "reftable");
        for (String file : List.of("packed-refs", "shallow", "info/exclude", "info/attributes", "info/grafts")) {
            copyFile(common, file);
        }
        copyFile(own, "HEAD");
        copyFile(own, "info/sparse-checkout");
        copyFile(own, "index");
        try (var shared = Files.newDirectoryStream(own, "sharedindex.*")) {
            for (Path file : shared) {
                copyFile(own, file.getFileName().toString());
            }
        }
        hideFilesThatWereLeftOut();
    }

    /** The directory with the HEAD and index of the project, or null without one. */
    private Path ownDirectory() throws IOException {
        Path git = project.resolve(".git");
        if (Files.isDirectory(git)) {
            return git.toRealPath();
        }
        if (!Files.isRegularFile(git)) {
            return null;
        }
        String place = Files.readString(git).replaceFirst("^gitdir:", "").strip();
        return project.resolve(place).toRealPath();
    }

    /** Each as its name, and after a line feed its value, if it has one. */
    private List<String> settings(Path file) throws IOException {
        String listed = git(project, "", "config", "--file", file.toString(), "--includes", "--list", "--null");
        return listed.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(listed.split("\0")));
    }

    private static String nameOf(String setting) {
        // The name of a branch or remote can't hold a line feed.
        return setting.lines().findFirst().orElse("");
    }

    private void writeSettings(List<String> settings) throws IOException {
        StringBuilder text = new StringBuilder();
        for (String setting : settings) {
            String name = nameOf(setting);
            if (!COPIED_SETTING.matcher(name).matches()) {
                continue;
            }
            int first = name.indexOf('.');
            int last = name.lastIndexOf('.');
            text.append('[').append(name, 0, first);
            if (first < last) {
                text.append(" \"")
                        .append(escaped(name.substring(first + 1, last)))
                        .append('"');
            }
            text.append("]\n\t").append(name.substring(last + 1));
            if (setting.length() > name.length()) {
                String value = setting.substring(name.length() + 1);
                text.append(" = \"")
                        .append(escaped(name.endsWith(".url") ? withoutSecrets(value) : value)
                                .replace("\n", "\\n"))
                        .append('"');
            }
            text.append('\n');
        }
        Files.writeString(target.resolve("config"), text + SETTINGS_OF_THE_COPY, StandardCharsets.ISO_8859_1);
    }

    private static String escaped(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String withoutSecrets(String url) {
        return url.replaceFirst("^(?i)(https?://)[^/]*@", "$1").replaceFirst("^([\\w+.-]+://[^/:@]*):[^/]*@", "$1@");
    }

    private void writeAlternates(Path objects) throws IOException {
        Set<String> places = new LinkedHashSet<>();
        addObjects(objects, places);
        Files.writeString(target.resolve("objects/info/alternates"), String.join("\n", places) + "\n");
    }

    /** With those that a repository borrows itself: git follows only a few levels. */
    private static void addObjects(Path objects, Set<String> places) throws IOException {
        String place = objects.toRealPath().toString().replace(java.io.File.separatorChar, '/');
        if (place.contains("\n")) {
            throw new IOException("Not one line: " + place);
        }
        Path alternates = objects.resolve("info/alternates");
        if (!places.add(place) || !Files.isRegularFile(alternates)) {
            return;
        }
        for (String line : Files.readAllLines(alternates)) {
            if (line.startsWith("\"")) {
                throw new IOException("A quoted path: " + line);
            }
            if (!line.isEmpty() && !line.startsWith("#") && Files.isDirectory(objects.resolve(line))) {
                addObjects(objects.resolve(line), places);
            }
        }
    }

    private void copyFile(Path from, String name) throws IOException {
        if (Files.isRegularFile(from.resolve(name))) {
            // Git compares the time of the index with those of the files.
            Files.copy(
                    from.resolve(name),
                    target.resolve(name),
                    StandardCopyOption.COPY_ATTRIBUTES,
                    StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void copyDirectory(Path from, String name) throws IOException {
        if (!Files.isDirectory(from.resolve(name))) {
            return;
        }
        Files.walkFileTree(from.resolve(name), new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path visited, BasicFileAttributes attributes) throws IOException {
                Files.createDirectories(target.resolve(from.relativize(visited)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (!isLock(file)) {
                    copyFile(from, from.relativize(file).toString());
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException failure) throws IOException {
                if (failure instanceof NoSuchFileException && isLock(file)) {
                    return FileVisitResult.CONTINUE;
                }
                throw failure;
            }

            private static boolean isLock(Path file) {
                return file.toString().endsWith(".lock");
            }
        });
    }

    /** The copy has no files that no build reads, such as those of an IDE; they must not look deleted. */
    private void hideFilesThatWereLeftOut() throws IOException {
        StringBuilder leftOut = new StringBuilder();
        for (String name : git(copy, "", "ls-files", "--deleted", "-z").split("\0")) {
            String decoded = new String(name.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
            if (!name.isEmpty() && Files.exists(project.resolve(decoded), LinkOption.NOFOLLOW_LINKS)) {
                leftOut.append(name).append('\0');
            }
        }
        if (!leftOut.isEmpty()) {
            git(copy, leftOut.toString(), "update-index", "--skip-worktree", "-z", "--stdin");
        }
    }

    /** Input and output are bytes, each as one character. */
    private String git(Path directory, String input, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(directory.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        isolate(builder.environment(), copy.getParent());
        builder.environment().put("GIT_OPTIONAL_LOCKS", "0");
        Process process = builder.start();
        Charset bytes = StandardCharsets.ISO_8859_1;
        try (var out = process.getOutputStream()) {
            out.write(input.getBytes(bytes));
        }
        String output = new String(process.getInputStream().readAllBytes(), bytes);
        if (process.onExit().join().exitValue() != 0) {
            throw new IOException("Failed: " + command);
        }
        return output;
    }
}
