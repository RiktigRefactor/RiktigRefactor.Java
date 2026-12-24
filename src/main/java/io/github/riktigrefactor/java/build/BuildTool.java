package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.agent.Recorder;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The build tools whose builds the tool can run. */
public enum BuildTool {
    MAVEN("Maven", List.of("pom.xml"), "mvnw", "mvn"),
    GRADLE(
            "Gradle",
            List.of("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts"),
            "gradlew",
            "gradle");

    private static final boolean IS_WINDOWS =
            System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    static final String INIT_SCRIPT = "riktig.init.gradle";
    private static final String GRADLE_TASK = "riktigCompileEverything";

    /**
     * Compiles every source set of every project, also those that no other task needs, and lists what can be another
     * version in the next build, as the agent does for Maven.
     */
    private static final String INIT_SCRIPT_TEXT = """
            def riktigLookups = new File('@FILE@')
            riktigLookups.parentFile.mkdirs()
            riktigLookups << "@GRADLE@\\n"
            def riktigAsked = { what ->
                synchronized (riktigLookups) {
                    riktigLookups << "@VERSIONS@${what}\\n"
                }
            }
            try {
                gradle.addListener(new DependencyResolutionListener() {
                    void beforeResolve(ResolvableDependencies dependencies) {}

                    void afterResolve(ResolvableDependencies dependencies) {
                        try {
                            dependencies.resolutionResult.allDependencies.each { dependency ->
                                def asked = dependency.requested
                                if (asked instanceof org.gradle.api.artifacts.component.ModuleComponentSelector) {
                                    def constraint = asked.versionConstraint
                                    def versions = [asked.version, constraint.requiredVersion,
                                            constraint.strictVersion, constraint.preferredVersion]
                                    if (versions.any { it ==~ /.*\\+|latest\\..*|[\\[(\\]].*|.*SNAPSHOT.*/ }) {
                                        riktigAsked(asked)
                                    }
                                }
                            }
                        } catch (Exception e) {
                            riktigAsked(e)
                        }
                    }
                })
            } catch (Exception e) {
                riktigAsked(e)
            }
            allprojects { project ->
                project.tasks.register('@TASK@') {
                    dependsOn(project.tasks.withType(JavaCompile))
                }
            }
            """;

    static String initScript(Path recordings) {
        String file =
                recordings.resolve("gradle" + Recorder.LOOKUPS_EXTENSION).toString();
        return INIT_SCRIPT_TEXT
                .replace("@FILE@", file.replace("\\", "\\\\").replace("'", "\\'"))
                .replace("@GRADLE@", Recorder.TELLS + "Gradle")
                .replace("@VERSIONS@", Recorder.ASKED_FOR_VERSIONS)
                .replace("@TASK@", GRADLE_TASK);
    }

    private final String displayName;
    private final List<String> buildFiles;
    private final String wrapper;
    private final String command;

    BuildTool(String displayName, List<String> buildFiles, String wrapper, String command) {
        this.displayName = displayName;
        this.buildFiles = buildFiles;
        this.wrapper = wrapper;
        this.command = command;
    }

    public String displayName() {
        return displayName;
    }

    static boolean hasABuildFile(Path directory) {
        return directory != null && (MAVEN.builds(directory) || GRADLE.builds(directory));
    }

    boolean builds(Path directory) {
        return buildFiles.stream().anyMatch(name -> Files.isRegularFile(directory.resolve(name)));
    }

    /**
     * The tool that builds the workspace, or null when it has no build file.
     *
     * @param workspace the workspace as it was named: its directory, or a build file in it
     */
    static BuildTool of(Path workspace, Path root) throws BuildProblem {
        for (BuildTool tool : values()) {
            if (Files.isRegularFile(workspace)
                    && tool.buildFiles.contains(workspace.getFileName().toString())) {
                return tool;
            }
        }
        boolean maven = MAVEN.builds(root);
        boolean gradle = GRADLE.builds(root);
        if (maven && gradle) {
            boolean mavenWrapper = MAVEN.wrapperIn(root) != null;
            boolean gradleWrapper = GRADLE.wrapperIn(root) != null;
            if (mavenWrapper == gradleWrapper) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The workspace has a Maven build and a Gradle build, and the tool can't tell which one counts.",
                        "Give the build file as the workspace, such as pom.xml.");
            }
            return mavenWrapper ? MAVEN : GRADLE;
        }
        return maven ? MAVEN : gradle ? GRADLE : null;
    }

    private Path wrapperIn(Path directory) {
        Path script =
                directory.resolve(IS_WINDOWS && this == MAVEN ? "mvnw.cmd" : IS_WINDOWS ? "gradlew.bat" : wrapper);
        return Files.isRegularFile(script) ? script : null;
    }

    /** How to run the project's own wrapper, from its directory or one around it, or else the installed tool. */
    private List<String> program(Path directory, Path top) throws BuildProblem {
        for (Path place = directory; place != null && place.startsWith(top); place = place.getParent()) {
            Path script = wrapperIn(place);
            if (script != null) {
                // The wrapper may lack permission to run, such as when git on Windows added it.
                return IS_WINDOWS ? List.of(script.toString()) : List.of("sh", script.toString());
            }
        }
        Path installed = onThePath(
                IS_WINDOWS ? List.of(command + ".cmd", command + ".bat", command + ".exe") : List.of(command));
        if (installed != null) {
            return List.of(installed.toString());
        }
        throw new BuildProblem(
                RefusalCodes.INPUT_HAS_ERRORS,
                "The workspace has a " + displayName + " build, but no " + wrapper + ", and " + command
                        + " is not on the path, so the tool can't learn how the code is compiled.",
                "Install " + displayName + ", or add its wrapper to the project.");
    }

    private static Path onThePath(List<String> names) {
        for (String entry : pathVariable().split(File.pathSeparator)) {
            for (String name : names) {
                if (!entry.isEmpty() && Files.isRegularFile(Path.of(entry).resolve(name))) {
                    return Path.of(entry).resolve(name);
                }
            }
        }
        return null;
    }

    /** The program that build tools run on when JAVA_HOME is not set, without links, or null when there is none. */
    static Path javaOnThePath() throws IOException {
        Path java = onThePath(List.of(IS_WINDOWS ? "java.exe" : "java"));
        return java == null ? null : java.toRealPath();
    }

    private static String pathVariable() {
        return System.getenv().entrySet().stream()
                .filter(variable -> "PATH".equalsIgnoreCase(variable.getKey()))
                .map(java.util.Map.Entry::getValue)
                .findFirst()
                .orElse("");
    }

    /** A command to run in a directory. */
    record Command(List<String> words, Path directory) {}

    /**
     * The commands that compile the workspace, in the order in which to try them, until one succeeds.
     *
     * @param directory the workspace in the copy
     * @param top the directory that was copied
     */
    List<Command> commands(Path directory, Path top, Path entry) throws BuildProblem, IOException {
        List<Command> commands = new ArrayList<>();
        List<String> program = program(directory, top);
        if (this == GRADLE) {
            List<String> words = new ArrayList<>(program);
            words.addAll(List.of(
                    "--no-daemon",
                    "--no-build-cache",
                    "--console=plain",
                    "-Dorg.gradle.configuration-cache=false",
                    "-Dorg.gradle.unsafe.configuration-cache=false",
                    "-Dorg.gradle.configureondemand=false",
                    // Another process would live on after the build.
                    "-Pkotlin.compiler.execution.strategy=in-process",
                    "--init-script",
                    entry.resolve(INIT_SCRIPT).toString(),
                    GRADLE_TASK));
            commands.add(new Command(words, directory));
            return commands;
        }
        List<List<String>> scopes = new ArrayList<>();
        Path aggregator = directory;
        for (Path parent = directory.getParent();
                parent != null && parent.startsWith(top) && MAVEN.builds(parent);
                parent = parent.getParent()) {
            aggregator = parent;
        }
        if (!aggregator.equals(directory)) {
            // The modules that this one needs are in the same build.
            scopes.add(List.of(
                    "--projects", aggregator.relativize(directory).toString().replace('\\', '/'), "--also-make"));
        }
        scopes.add(List.of());
        // Most builds need no more than the first phase; some use what another module packages.
        boolean hasModules = scopes.size() > 1
                || Files.readString(directory.resolve("pom.xml"), StandardCharsets.ISO_8859_1)
                        .contains("<module");
        for (String phase : hasModules ? List.of("test-compile", "package") : List.of("test-compile")) {
            for (List<String> scope : scopes) {
                List<String> words = new ArrayList<>(program);
                words.addAll(List.of(
                        "--batch-mode", "-Dstyle.color=never", "-DskipTests", "-Dmaven.build.cache.enabled=false"));
                words.addAll(scope);
                words.add(phase);
                commands.add(new Command(words, scope.isEmpty() ? directory : aggregator));
            }
        }
        return commands;
    }

    /** The part of the build's output that says why it failed. */
    String whatWentWrong(List<String> output) {
        List<String> lines = new ArrayList<>();
        if (this == MAVEN) {
            for (String line : output) {
                if (line.startsWith("[ERROR]") && line.length() > "[ERROR] ".length()) {
                    lines.add(line.substring("[ERROR] ".length()).strip());
                }
            }
        } else {
            int start = output.indexOf("* What went wrong:");
            if (start >= 0) {
                for (String line : output.subList(start + 1, output.size())) {
                    if (line.startsWith("* ")) {
                        break;
                    }
                    lines.add(line.strip());
                }
            }
        }
        lines.removeIf(String::isBlank);
        if (lines.isEmpty()) {
            lines.addAll(output.subList(Math.max(0, output.size() - 10), output.size()));
        }
        return String.join("\n", lines.subList(0, Math.min(6, lines.size())));
    }
}
