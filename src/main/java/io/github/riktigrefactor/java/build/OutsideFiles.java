package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.RefusalCodes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Files that a build names and that are outside the directory that is copied, such as a parent pom.xml or an included
 * build next to it. The build in the copy would not find them, and could go on without them.
 */
final class OutsideFiles {
    private static final Pattern PATH_UPWARDS = Pattern.compile(
            "(?<![\\w./:-])(?:\\$\\{?[\\w.]+}?/)?((?:\\.\\.[/\\\\])+[\\w.-]+(?:[/\\\\][\\w.-]+)*|\\.\\.(?=</relativePath>))");
    private static final Pattern PARENT = Pattern.compile("<parent>(.*?)</parent>", Pattern.DOTALL);
    private static final Pattern ARTIFACT = Pattern.compile("<artifactId>\\s*([^<\\s]+)\\s*</artifactId>");
    private static final Pattern RELATIVE_PATH =
            Pattern.compile("<relativePath\\s*(?:/>|>\\s*([^<]*?)\\s*</relativePath>)");
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    private OutsideFiles() {}

    static void checkThatNoneIsNamed(ProjectFiles files) throws IOException, BuildProblem {
        for (Path file : files.files) {
            String name = file.getFileName().toString();
            boolean isPom = "pom.xml".equals(name);
            if (!(isPom || name.endsWith(".gradle") || name.endsWith(".gradle.kts"))
                    || !Files.isRegularFile(files.directory.resolve(file))) {
                continue;
            }
            Path script = files.directory.resolve(file);
            String text = new String(Files.readAllBytes(script), StandardCharsets.UTF_8);
            if (isPom) {
                text = COMMENT.matcher(text).replaceAll("");
                Matcher parent = PARENT.matcher(text);
                if (parent.find()) {
                    checkParent(files, file, parent.group(1));
                    text = parent.replaceFirst("");
                }
            }
            Matcher paths = PATH_UPWARDS.matcher(text);
            while (paths.find()) {
                Path outside = outside(files.directory, script.getParent(), paths.group(1));
                if (outside != null) {
                    throw problem(files, file, outside);
                }
            }
        }
    }

    /** Maven takes the file at the relative path only when it is the parent that is asked for. */
    private static void checkParent(ProjectFiles files, Path file, String parent) throws IOException, BuildProblem {
        Matcher relative = RELATIVE_PATH.matcher(parent);
        String path = relative.find() ? relative.group(1) == null ? "" : relative.group(1) : "../pom.xml";
        if (path.isEmpty()) {
            return;
        }
        Path place = outside(files.directory, files.directory.resolve(file).getParent(), path);
        if (place != null && Files.isDirectory(place)) {
            place = place.resolve("pom.xml");
        }
        if (place == null || !Files.isRegularFile(place)) {
            return;
        }
        String text = COMMENT.matcher(new String(Files.readAllBytes(place), StandardCharsets.UTF_8))
                .replaceAll("");
        Matcher artifact = ARTIFACT.matcher(PARENT.matcher(text).replaceFirst(""));
        Matcher wanted = ARTIFACT.matcher(parent);
        if (artifact.find() && wanted.find() && artifact.group(1).equals(wanted.group(1))) {
            throw problem(files, file, place);
        }
    }

    /** What the path leads to when that exists and is outside the directory; otherwise null. */
    private static Path outside(Path top, Path from, String path) {
        try {
            // A path in a script can be relative to a directory above that of the script.
            for (Path base = from; base != null && base.startsWith(top); base = base.getParent()) {
                Path place = base.resolve(path.replace('\\', '/')).normalize();
                if (Files.exists(place)) {
                    return place.startsWith(top) || top.startsWith(place) ? null : place;
                }
            }
        } catch (InvalidPathException e) {
            // It is no path.
        }
        return null;
    }

    private static BuildProblem problem(ProjectFiles files, Path file, Path outside) {
        return new BuildProblem(
                RefusalCodes.INPUT_HAS_ERRORS,
                "The build file " + file.toString().replace('\\', '/') + " uses " + outside
                        + ", which is outside " + files.directory
                        + ". The tool runs the build in a copy of that directory alone, where it could compile something"
                        + " else.",
                "Put both in one git repository, whose directory the tool copies as a whole.");
    }
}
