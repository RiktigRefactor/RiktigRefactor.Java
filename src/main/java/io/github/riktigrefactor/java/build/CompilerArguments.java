package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.RefusalCodes;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The arguments of one recorded compilation, taken apart. Paths are absolute. */
final class CompilerArguments {
    /** Options that name something by a path that the tool would have to map, and does not. */
    private static final Set<String> UNSUPPORTED = Set.of(
            "--module-source-path",
            "--module",
            "-m",
            "--upgrade-module-path",
            "-bootclasspath",
            "--boot-class-path",
            "-Xbootclasspath",
            "-Xbootclasspath/a:",
            "-Xbootclasspath/p:",
            "-extdirs",
            "-endorseddirs",
            "-Djava.ext.dirs",
            "-Djava.endorsed.dirs",
            "--system");

    /** Options with a value that change neither what the code means nor what it becomes. */
    private static final Set<String> IRRELEVANT_WITH_VALUE = Set.of(
            "-h", "-Xmaxerrs", "-Xmaxwarns", "-Xstdout", "--module-version", "--default-module-for-created-files");

    private static final List<String> IRRELEVANT_PREFIXES = List.of(
            "-Xlint",
            "-Xdoclint",
            "-Xdiags",
            "-XD",
            "-J",
            "-implicit",
            "-g",
            "-Werror",
            "-nowarn",
            "-verbose",
            "-deprecation",
            "--should-stop",
            "-Xpkginfo",
            "-Xprefer",
            "-Xmaxerrs",
            "-Xmaxwarns");

    private static final Set<String> KEPT_WITH_VALUE =
            Set.of("--add-exports", "--add-reads", "--add-modules", "--limit-modules", "--add-opens");

    /** Plugins of the compiler that report about the code and change nothing in it. */
    private static final Set<String> CHECKING_PLUGINS = Set.of("ErrorProne", "SemanticDB", "semanticdb");

    private final Recording recording;
    Path output;
    Path generatedSources;
    List<Path> classPath = List.of();
    List<Path> modulePath = List.of();
    /** Null when the build gives none. */
    List<Path> processorPath;

    String release;
    String source;
    String target;
    String proc;
    String processors;
    Charset encoding;
    /** The paths of each patched module. */
    final Map<String, List<Path>> patchedModules = new LinkedHashMap<>();
    /** What is passed on as it is: each option, joined to its value by {@code =} when it has one. */
    final List<String> others = new ArrayList<>();
    /** The {@code -A} options. */
    final List<String> processorOptions = new ArrayList<>();

    CompilerArguments(Recording recording) throws BuildProblem {
        this.recording = recording;
        this.encoding = Charset.forName(recording.defaultEncoding());
        recording.locations().forEach((location, paths) -> {
            List<Path> resolved = paths.stream().map(this::resolve).toList();
            switch (location) {
                case "CLASS_PATH" -> classPath = resolved;
                case "MODULE_PATH" -> modulePath = resolved;
                case "ANNOTATION_PROCESSOR_PATH" -> processorPath = resolved;
                case "CLASS_OUTPUT" -> output = resolved.getFirst();
                case "SOURCE_OUTPUT" -> generatedSources = resolved.getFirst();
                default -> {}
            }
        });
        List<String> arguments = recording.arguments();
        for (int i = 0; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            int equals = argument.startsWith("--") ? argument.indexOf('=') : -1;
            String name = equals < 0 ? argument : argument.substring(0, equals);
            boolean takesValue = takesValue(name);
            String value = takesValue
                    ? equals >= 0 ? argument.substring(equals + 1) : i + 1 < arguments.size() ? arguments.get(++i) : ""
                    : null;
            read(name, value, argument);
        }
    }

    private static boolean takesValue(String name) {
        return IRRELEVANT_WITH_VALUE.contains(name)
                || KEPT_WITH_VALUE.contains(name)
                || UNSUPPORTED.contains(name) && !name.startsWith("-X") && !name.startsWith("-D")
                || switch (name) {
                    case "-d",
                            "-s",
                            "-classpath",
                            "-cp",
                            "--class-path",
                            "-sourcepath",
                            "--source-path",
                            "-p",
                            "--module-path",
                            "-processorpath",
                            "--processor-path",
                            "--processor-module-path",
                            "-processor",
                            "-source",
                            "--source",
                            "-target",
                            "--target",
                            "--release",
                            "-encoding",
                            "--patch-module" -> true;
                    default -> false;
                };
    }

    private void read(String name, String value, String argument) throws BuildProblem {
        switch (name) {
            case "-d" -> output = resolve(value);
            case "-s" -> generatedSources = resolve(value);
            case "-classpath", "-cp", "--class-path" -> classPath = paths(value);
            case "-p", "--module-path" -> modulePath = paths(value);
            case "-processorpath", "--processor-path", "--processor-module-path" -> processorPath = paths(value);
            case "-processor" -> processors = value;
            case "-source", "--source" -> source = value;
            case "-target", "--target" -> target = value;
            case "--release" -> release = value;
            case "-encoding" -> encoding = Charset.forName(value);
            case "--patch-module" -> {
                int equals = value.indexOf('=');
                patchedModules
                        .computeIfAbsent(value.substring(0, equals), module -> new ArrayList<>())
                        .addAll(paths(value.substring(equals + 1)));
            }
            // Every file that the build compiles is named, so nothing has to be found there.
            case "-sourcepath", "--source-path" -> {}
            default -> readOther(name, value, argument);
        }
    }

    private void readOther(String name, String value, String argument) throws BuildProblem {
        if (UNSUPPORTED.contains(name) || name.startsWith("-Xbootclasspath")) {
            throw new BuildProblem(
                    RefusalCodes.INPUT_HAS_ERRORS,
                    "The build passes " + name + " to the compiler, which the tool does not support.",
                    null);
        }
        if (name.startsWith("-proc:")) {
            proc = name.substring("-proc:".length());
        } else if (name.startsWith("-A")) {
            processorOptions.add(name);
        } else if (name.startsWith("-Xplugin:")) {
            String plugin = name.substring("-Xplugin:".length()).trim().split("\\s")[0];
            if (!CHECKING_PLUGINS.contains(plugin)) {
                throw new BuildProblem(
                        RefusalCodes.ANNOTATION_PROCESSOR,
                        "The build compiles with the compiler plugin " + plugin
                                + ", which can change what the code means.",
                        null);
            }
        } else if (KEPT_WITH_VALUE.contains(name)) {
            others.add(name + "=" + value);
        } else if (!IRRELEVANT_WITH_VALUE.contains(name)
                && IRRELEVANT_PREFIXES.stream().noneMatch(name::startsWith)) {
            others.add(argument);
        }
    }

    /** The Java that compiled, as a number. */
    int javaVersion() {
        String version = recording.javaVersion();
        return Integer.parseInt(version.startsWith("1.") ? version.substring(2) : version.split("\\.")[0]);
    }

    Path javaHome() {
        return recording.javaHome();
    }

    /** The version of the language, as a number. */
    int languageVersion() {
        String version = release != null ? release : source;
        return version == null
                ? javaVersion()
                : Integer.parseInt(version.startsWith("1.") ? version.substring(2) : version);
    }

    boolean readsAsUtf8() {
        return StandardCharsets.UTF_8.equals(encoding);
    }

    private List<Path> paths(String value) {
        List<Path> paths = new ArrayList<>();
        for (String path : value.split(File.pathSeparator)) {
            if ("*".equals(path) || path.endsWith("/*") || path.endsWith(File.separator + "*")) {
                File[] jars = resolve("*".equals(path) ? "." : path.substring(0, path.length() - 2))
                        .toFile()
                        .listFiles((directory, name) -> name.endsWith(".jar") || name.endsWith(".JAR"));
                for (File jar : jars == null ? new File[0] : jars) {
                    paths.add(jar.toPath());
                }
            } else if (!path.isEmpty()) {
                paths.add(resolve(path));
            }
        }
        return paths;
    }

    private Path resolve(String path) {
        return recording.directory().resolve(path).normalize();
    }

    List<Path> files() {
        return recording.files().stream().map(this::resolve).toList();
    }
}
