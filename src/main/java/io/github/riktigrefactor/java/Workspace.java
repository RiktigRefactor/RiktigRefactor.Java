package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Token;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The .java files under a directory, by path relative to it with '/' separators, and the paths of the other files that
 * can name what they declare.
 *
 * @param built the texts of the .java files that the build compiles too and that no refactoring edits, such as those
 *     that it generates
 */
public record Workspace(Path root, Map<String, String> sources, List<String> otherFiles, Map<String, String> built) {
    private static final String PACKAGES_OF_NODE = "node_modules";
    private static final Set<String> BUILD_OUTPUT_DIRECTORIES = Set.of("target", "build", "out");
    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts");

    /** Loads a directory, or the directory of a build file such as pom.xml. */
    public static Workspace load(Path path) throws IOException, InputException {
        Path root = rootOf(path);
        // A walk does not go into the directory that it starts at when that is a link.
        Path directory = root.toRealPath();
        List<Path> linkedDirectories = new ArrayList<>();
        Map<String, String> sources = new TreeMap<>();
        List<String> otherFiles = new ArrayList<>();
        for (Path file : filesUnder(directory, linkedDirectories)) {
            Path relative = directory.relativize(file);
            if (isOutsideTheProgram(directory, relative, file)) {
                continue;
            }
            if (isJavaFile(file)) {
                sources.put(nameOf(relative), read(file, relative));
            } else {
                otherFiles.add(nameOf(relative));
            }
        }
        for (Path link : linkedDirectories) {
            checkThatItsSourcesAreRead(link, directory, sources.keySet());
        }
        return new Workspace(root, sources, otherFiles, Map.of());
    }

    Workspace withBuilt(Map<String, String> texts) {
        return new Workspace(root, sources, otherFiles, texts);
    }

    Workspace withOtherFiles(List<String> added) {
        List<String> files = new ArrayList<>(otherFiles);
        files.addAll(added);
        return new Workspace(root, sources, files, built);
    }

    /** The text of a file of the workspace. In a file that is not Java, bytes that are not UTF-8 are replaced. */
    public String textOf(String file) {
        String source = sources.getOrDefault(file, built.get(file));
        if (source != null) {
            return source;
        }
        try {
            return new String(Files.readAllBytes(root.resolve(file)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Path> filesUnder(Path directory, List<Path> linkedDirectories) throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path visited, BasicFileAttributes attributes) {
                return !visited.equals(directory) && isHidden(visited)
                        ? FileVisitResult.SKIP_SUBTREE
                        : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (attributes.isSymbolicLink() && Files.isDirectory(file)) {
                    if (!isHidden(file)) {
                        linkedDirectories.add(file);
                    }
                } else if (isJavaFile(file)
                        || Files.isRegularFile(file)
                                && OtherFiles.canNameDeclarations(nameOf(directory.relativize(file)))) {
                    files.add(file);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return files;
    }

    private static boolean isHidden(Path path) {
        return path.getFileName().toString().startsWith(".");
    }

    private static boolean isJavaFile(Path file) {
        return file.toString().endsWith(".java") && Files.isRegularFile(file);
    }

    private static String nameOf(Path relative) {
        return relative.toString().replace('\\', '/');
    }

    private static String read(Path file, Path relative) throws IOException, InputException {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            throw new InputException("The file " + nameOf(relative)
                    + " is not UTF-8, the only encoding that the tool reads. Convert it first.");
        }
    }

    /** A build may compile what a link leads to, but the walk does not go there, so its uses would be missed. */
    private static void checkThatItsSourcesAreRead(Path link, Path directory, Set<String> read)
            throws IOException, InputException {
        Path[] unread = new Path[1];
        Files.walkFileTree(link, Set.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path visited, BasicFileAttributes attributes) {
                return isHidden(visited) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (isJavaFile(file) && !isOutsideTheProgram(directory, directory.relativize(file), file)) {
                    Path real = file.toRealPath();
                    if (!real.startsWith(directory) || !read.contains(nameOf(directory.relativize(real)))) {
                        unread[0] = file;
                        return FileVisitResult.TERMINATE;
                    }
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException failure) {
                // A link to a directory around it, which is being walked already.
                return FileVisitResult.CONTINUE;
            }
        });
        if (unread[0] != null) {
            throw new InputException("The directory " + nameOf(directory.relativize(link))
                    + " is a link to a directory with .java files that the workspace does not hold, such as "
                    + nameOf(directory.relativize(unread[0]))
                    + ". The tool does not read them, so it could miss uses in them."
                    + " Use as the workspace a directory that holds both.");
        }
    }

    /** The absolute directory of the workspace that {@code path} names. */
    public static Path rootOf(Path path) {
        return (Files.isDirectory(path) ? path : path.toAbsolutePath().getParent())
                .toAbsolutePath()
                .normalize();
    }

    /**
     * Whether the file is below a directory for build output or for packages of Node.js. Such a name can also be that
     * of a package, of a directory of sources below {@code src} (unless it is next to a build file), or of a module with
     * a build file of its own.
     */
    private static boolean isOutsideTheProgram(Path directory, Path relative, Path file) throws IOException {
        int directories = relative.getNameCount() - 1;
        boolean isBelowSrc = false;
        for (int i = 0; i < directories; i++) {
            String name = relative.getName(i).toString();
            Path parent = i == 0 ? directory : directory.resolve(relative.subpath(0, i));
            boolean mayBeOutput = BUILD_OUTPUT_DIRECTORIES.contains(name) && (!isBelowSrc || holdsABuildFile(parent));
            if ((mayBeOutput || PACKAGES_OF_NODE.equals(name))
                    && !holdsABuildFile(directory.resolve(relative.subpath(0, i + 1)))
                    && !isInItsPackage(relative, i, file)) {
                return true;
            }
            isBelowSrc |= "src".equals(name);
        }
        return false;
    }

    /** Whether a directory is hidden, for build output, or for packages of Node.js. */
    static boolean isNotOfTheProgram(Path directory) {
        String name = directory.getFileName().toString();
        return isHidden(directory)
                || PACKAGES_OF_NODE.equals(name)
                || BUILD_OUTPUT_DIRECTORIES.contains(name) && holdsABuildFile(directory.getParent());
    }

    private static boolean holdsABuildFile(Path directory) {
        return BUILD_FILES.stream().anyMatch(name -> Files.exists(directory.resolve(name)));
    }

    /** Whether the {@code index}th directory of the path is one that the file's package names. */
    private static boolean isInItsPackage(Path relative, int index, Path file) throws IOException {
        if (!isJavaFile(file)) {
            return false;
        }
        List<String> names = packageOf(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        int first = relative.getNameCount() - 1 - names.size();
        if (index < first || first < 0) {
            return false;
        }
        for (int i = 0; i < names.size(); i++) {
            if (!relative.getName(first + i).toString().equals(names.get(i))) {
                return false;
            }
        }
        return true;
    }

    static List<String> packageOf(String text) {
        List<String> names = new ArrayList<>();
        boolean isInDeclaration = false;
        for (Token token : Lexer.tokenize(text)) {
            if (isInDeclaration && ";".equals(token.text())) {
                return names;
            }
            if (isInDeclaration && token.kind() == Token.Kind.IDENTIFIER) {
                names.add(token.text());
            }
            if ("import".equals(token.text()) || "{".equals(token.text())) {
                break;
            }
            isInDeclaration |= "package".equals(token.text());
        }
        return List.of();
    }
}
