package io.github.riktigrefactor.java.build;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The builds around a directory, as far as their files tell without running them. Those above the git repository of the
 * directory are not looked at.
 */
public final class EnclosingProject {
    private static final Pattern SOURCE_DIRECTORY = Pattern.compile("src/[^/]+/(java|kotlin|groovy|scala)(/.*)?");
    private static final Pattern XML_COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern MODULE_IN_POM = Pattern.compile("<(?:module|subproject)>\\s*([^<]+?)\\s*<");
    private static final Pattern DIRECTORY_IN_POM =
            Pattern.compile("<(?:sourceDirectory|testSourceDirectory|source)>\\s*([^<]+?)\\s*<");
    private static final Pattern INCLUDED_BUILD = Pattern.compile("includeBuild\\s*\\(?\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern LINE_WITH_SOURCE_DIRECTORIES = Pattern.compile(".*\\bsrcDirs?\\b.*");
    private static final Pattern QUOTED = Pattern.compile("['\"]([^'\"]+)['\"]");

    private EnclosingProject() {}

    /** The nearest directory around this one that has a build file, or null. */
    public static Path around(Path directory) {
        for (Path place = above(directory); place != null; place = above(place)) {
            if (BuildTool.hasABuildFile(place)) {
                return place;
            }
        }
        return null;
    }

    /**
     * The project that has the directory, which has no build file, among its sources, or null. It is the outermost build
     * that has that project.
     */
    static Path ofSources(Path directory) throws IOException {
        for (Path project = above(directory); project != null; project = above(project)) {
            if (BuildTool.hasABuildFile(project) && isSourceOf(project, directory)) {
                Path whole = including(BuildTool.MAVEN, project);
                return whole.equals(project) ? including(BuildTool.GRADLE, project) : whole;
            }
        }
        return null;
    }

    /** The outermost build that has this one as a module, or this one. */
    static Path including(BuildTool tool, Path build) throws IOException {
        Path result = build;
        for (Path place = above(build); place != null; place = above(place)) {
            if (tool == BuildTool.MAVEN ? listsModule(place, result) : includesProject(place, result)) {
                result = place;
            }
        }
        return result;
    }

    private static Path above(Path directory) {
        return Files.exists(directory.resolve(".git")) ? null : directory.getParent();
    }

    private static boolean listsModule(Path project, Path module) throws IOException {
        Matcher listed = MODULE_IN_POM.matcher(pomOf(project));
        while (listed.find()) {
            Path named = resolve(project, listed.group(1));
            if (named != null && (named.equals(module) || named.equals(module.resolve("pom.xml")))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gradle takes a directory without settings of its own to be part of the build with the nearest settings around it.
     */
    private static boolean includesProject(Path around, Path project) throws IOException {
        String settings = settingsOf(around);
        if (settings == null) {
            return false;
        }
        if (settingsOf(project) == null) {
            return true;
        }
        Matcher included = INCLUDED_BUILD.matcher(settings);
        while (included.find()) {
            if (project.equals(resolve(around, included.group(1)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSourceOf(Path project, Path directory) throws IOException {
        String relative = nameOf(project.relativize(directory));
        if (isConventional(project, relative) || isDeclared(project, directory)) {
            return true;
        }
        String settings = settingsOf(project);
        if (settings == null) {
            return false;
        }
        for (int end = relative.length(); end > 0; end = relative.lastIndexOf('/', end - 1)) {
            String subproject = relative.substring(0, end);
            Pattern named =
                    Pattern.compile("['\"]:?" + Pattern.quote(subproject).replace("/", "\\E[:/]\\Q") + "['\"]");
            String rest = relative.substring(Math.min(relative.length(), end + 1));
            if (named.matcher(settings).find()
                    && (rest.isEmpty() || isConventional(project.resolve(subproject), rest))) {
                return true;
            }
        }
        return false;
    }

    /** Whether the path, relative to a project, is one where Maven and Gradle keep sources. */
    private static boolean isConventional(Path project, String relative) {
        if (SOURCE_DIRECTORY.matcher(relative).matches()) {
            return true;
        }
        return List.of("src", "src/main", "src/test").contains(relative)
                && (Files.isDirectory(project.resolve("src/main/java"))
                        || Files.isDirectory(project.resolve("src/test/java")));
    }

    private static boolean isDeclared(Path project, Path directory) throws IOException {
        Matcher inPom = DIRECTORY_IN_POM.matcher(pomOf(project));
        while (inPom.find()) {
            if (isBelow(project, inPom.group(1).replaceFirst("^\\$\\{(project\\.)?basedir}/", ""), directory)) {
                return true;
            }
        }
        for (String file : List.of("build.gradle", "build.gradle.kts")) {
            Matcher line = LINE_WITH_SOURCE_DIRECTORIES.matcher(textOf(project.resolve(file)));
            while (line.find()) {
                Matcher named = QUOTED.matcher(line.group());
                while (named.find()) {
                    if (isBelow(project, named.group(1), directory)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isBelow(Path project, String declared, Path directory) {
        Path source = resolve(project, declared);
        return source != null && directory.startsWith(source);
    }

    private static Path resolve(Path directory, String name) {
        try {
            return directory.resolve(name).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private static String pomOf(Path directory) throws IOException {
        return XML_COMMENT.matcher(textOf(directory.resolve("pom.xml"))).replaceAll("");
    }

    /** The text of the Gradle settings of a directory, or null when it has none. */
    private static String settingsOf(Path directory) throws IOException {
        for (String file : List.of("settings.gradle", "settings.gradle.kts")) {
            if (Files.isRegularFile(directory.resolve(file))) {
                return textOf(directory.resolve(file));
            }
        }
        return null;
    }

    private static String textOf(Path file) throws IOException {
        return Files.isRegularFile(file) ? new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1) : "";
    }

    private static String nameOf(Path relative) {
        return relative.toString().replace('\\', '/');
    }
}
