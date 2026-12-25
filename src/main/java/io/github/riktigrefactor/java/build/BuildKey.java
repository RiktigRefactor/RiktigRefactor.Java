package io.github.riktigrefactor.java.build;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Everything that decides how a build compiles, but for the libraries, which {@link ProjectBuild} checks. Each part
 * has a name, so that the tool can say which one a build runs again for.
 *
 * <p>Which variables a build reads can't be seen: scripts, git and other programs that it starts read them too. So all
 * count, except those that are known not to reach what it compiles.
 */
final class BuildKey {
    private static final String VARIABLE = "the environment variable ";
    private static final int MOST_CHANGES_NAMED = 3;

    /** Variables that differ between terminals, and that no build should read. */
    private static final Set<String> VOLATILE_VARIABLES = Set.of(
            "PWD",
            "OLDPWD",
            "SHLVL",
            "_",
            "COLUMNS",
            "LINES",
            "WINDOWID",
            "TERM",
            "COLORTERM",
            "TERM_PROGRAM",
            "TERM_PROGRAM_VERSION",
            "TERM_SESSION_ID",
            "TMUX",
            "TMUX_PANE",
            "STY",
            "SSH_CLIENT",
            "SSH_CONNECTION",
            "SSH_TTY",
            "SSH_AUTH_SOCK",
            "WT_SESSION",
            "WT_PROFILE_ID",
            "SESSIONNAME",
            "PROMPT",
            "PS1",
            "GPG_TTY",
            "KITTY_WINDOW_ID",
            "DBUS_SESSION_BUS_ADDRESS",
            "TRACEPARENT",
            "TRACESTATE",
            ProjectBuild.CACHE_VARIABLE,
            ProjectBuild.MINUTES_VARIABLE);

    /**
     * Variables of terminals and shells for what is typed and shown, which count only when the project names them.
     */
    private static final Pattern FOR_TYPING_AND_SHOWING =
            Pattern.compile("PS[0-9]|PROMPT_.*|HIST(?:FILE|SIZE|CONTROL|FILESIZE|TIMEFORMAT|IGNORE)|LS_?COLORS|INPUTRC"
                    + "|TERMINFO|VTE_VERSION|LC_TERMINAL(?:_VERSION)?|WINDOW|SECURITYSESSIONID"
                    + "|(?:ITERM|KITTY|KONSOLE|GNOME_TERMINAL|ALACRITTY|WEZTERM|GHOSTTY|ZELLIJ|VSCODE)_.*");

    /** Variables that programs that start others give a new value each time. */
    private static final Pattern IDENTIFIES_A_CALL = Pattern.compile(
            "(?:.*_)?(?:SESSION|INVOCATION|REQUEST|CONVERSATION|CORRELATION|TRACE|SPAN|PROCESS|TASK|THREAD|CALL|RUN)"
                    + "_?U?ID|.*_P?PID|JOURNAL_STREAM");

    private final Map<String, String> parts = new TreeMap<>();

    /** @param agent the jar of the agent that records a build */
    static BuildKey of(ProjectFiles files, Map<String, String> environment, byte[] agent) throws IOException {
        BuildKey key = new BuildKey();
        String version = BuildKey.class.getPackage().getImplementationVersion();
        key.parts.put("the version of this tool", (version == null ? "unknown" : version) + " " + hash(agent));
        key.parts.put("a file of the project that is not Java, or the list of its files", files.hashOfInputs());
        for (var variable : environment.entrySet()) {
            if (counts(variable.getKey(), files)) {
                key.parts.put(VARIABLE + variable.getKey(), variable.getValue());
            }
        }
        key.parts.put(
                "the Java that runs the build", System.getProperty("java.home") + " " + BuildTool.javaOnThePath());
        for (Path file : settings(files, environment)) {
            if (Files.isRegularFile(file)) {
                key.parts.put("the file " + file, hash(Files.readAllBytes(file)));
            }
        }
        return key;
    }

    private static boolean counts(String variable, ProjectFiles files) throws IOException {
        String name = variable.toUpperCase(Locale.ROOT);
        if (VOLATILE_VARIABLES.contains(name) || name.startsWith("CLAUDE")) {
            return false;
        }
        boolean isKnownNotToMatter = IDENTIFIES_A_CALL.matcher(name).matches()
                || FOR_TYPING_AND_SHOWING.matcher(name).matches();
        return !isKnownNotToMatter || files.areToldOf(variable);
    }

    /** The user's settings of Maven and Gradle. */
    private static List<Path> settings(ProjectFiles files, Map<String, String> environment) throws IOException {
        Path home = Path.of(System.getProperty("user.home"));
        List<Path> settings = new ArrayList<>(List.of(
                home.resolve(".m2/settings.xml"),
                home.resolve(".m2/settings-security.xml"),
                home.resolve(".m2/toolchains.xml"),
                home.resolve(".mavenrc"),
                home.resolve(".gradle/gradle.properties"),
                home.resolve(".gradle/init.gradle"),
                home.resolve(".gradle/init.gradle.kts")));
        String gradleHome = environment.get("GRADLE_USER_HOME");
        Path gradle = gradleHome == null ? home.resolve(".gradle") : Path.of(gradleHome);
        settings.add(gradle.resolve("gradle.properties"));
        settings.add(gradle.resolve("init.gradle"));
        settings.add(gradle.resolve("init.gradle.kts"));
        if (Files.isDirectory(gradle.resolve("init.d"))) {
            try (var scripts = Files.list(gradle.resolve("init.d"))) {
                settings.addAll(scripts.sorted().toList());
            }
        }
        settings.addAll(filesNamedByOptions(files, environment));
        return settings;
    }

    /** Such as the settings that {@code --settings} in .mvn/maven.config names. */
    private static List<Path> filesNamedByOptions(ProjectFiles files, Map<String, String> environment)
            throws IOException {
        List<String> options = new ArrayList<>();
        for (Path file : files.files) {
            if (file.endsWith(".mvn/maven.config") || file.endsWith(".mvn/jvm.config")) {
                options.add(new String(Files.readAllBytes(files.directory.resolve(file)), StandardCharsets.UTF_8));
            }
        }
        for (String variable : List.of("MAVEN_ARGS", "MAVEN_OPTS", "GRADLE_OPTS")) {
            options.add(environment.getOrDefault(variable, ""));
        }
        List<Path> named = new ArrayList<>();
        for (String word : String.join(" ", options).split("[\\s=\"']+")) {
            try {
                Path file = files.directory.resolve(word).normalize();
                if (!word.isEmpty() && Files.isRegularFile(file)) {
                    named.add(file);
                }
            } catch (InvalidPathException e) {
                // It is no path.
            }
        }
        return named;
    }

    private static String hash(byte[] bytes) {
        return HexFormat.of().formatHex(ProjectFiles.digest().digest(bytes));
    }

    /** One value for all parts. */
    String whole() {
        List<String> all = new ArrayList<>();
        parts.forEach((name, value) -> all.add(name + "=" + value));
        return ProjectBuild.hash(all);
    }

    /**
     * What {@link #whatChangedSince} needs to know of this key later. A value can be a secret, so what is kept of it
     * is too short to tell it from others.
     */
    Map<String, Object> traces() {
        Map<String, Object> traces = new LinkedHashMap<>();
        parts.forEach((name, value) ->
                traces.put(name, hash(value.getBytes(StandardCharsets.UTF_8)).substring(0, 4)));
        return traces;
    }

    /** What is not as it was, in words, such as "the environment variable CI is new"; null when that can't be told. */
    String whatChangedSince(Map<?, ?> earlierTraces) {
        Map<String, Object> traces = traces();
        List<String> changes = new ArrayList<>();
        traces.forEach((name, trace) -> {
            Object earlier = earlierTraces.get(name);
            if (earlier == null) {
                changes.add(name + " is new");
            } else if (!earlier.equals(trace)) {
                changes.add(name + " changed");
            }
        });
        earlierTraces.keySet().stream()
                .filter(name -> !traces.containsKey(name))
                .forEach(name -> changes.add(name + " is gone"));
        if (changes.isEmpty()) {
            return null;
        }
        return String.join(", ", changes.subList(0, Math.min(MOST_CHANGES_NAMED, changes.size())))
                + (changes.size() > MOST_CHANGES_NAMED ? " and more" : "");
    }
}
