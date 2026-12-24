package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.agent.CompilerAgent;
import io.github.riktigrefactor.java.agent.Recorder;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.protocol.Json;
import io.github.riktigrefactor.java.protocol.JsonReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;

/**
 * A run of the project's own Maven or Gradle build, in a copy of the project, with every use of the compiler recorded.
 *
 * <p>A run is kept outside the workspace, and used again only when nothing that it depended on has changed.
 */
final class ProjectBuild implements AutoCloseable {
    /** The variable that names another directory to keep builds in. */
    static final String CACHE_VARIABLE = "RIKTIG_CACHE_DIR";

    private static final Pattern PLUGIN_THAT_READS_GIT =
            Pattern.compile("(?<![a-z])j?git(?!hub|lab|ter|ee|book)|buildnumber", Pattern.CASE_INSENSITIVE);

    private static final Pattern READS_GIT = Pattern.compile(
            ">\\s*git\\s*<|['\"]git['\" ]|\\bgit (?:describe|rev-parse|rev-list|log|show|tag)|jgit|\\.git/|\\.git['\"]"
                    + "|git-?(?:version|properties|commit)|grgit|axion|reckon|nebula\\.release|versioning",
            Pattern.CASE_INSENSITIVE);

    private static final String MANIFEST = "manifest.json";
    private static final int KEPT_BUILDS = 3;
    /** A file lock is for the whole process, so threads need another one. */
    private static final Object ONE_AT_A_TIME = new Object();
    /** The variable that names another number of minutes to wait for a build. */
    static final String MINUTES_VARIABLE = "RIKTIG_BUILD_MINUTES";

    private static final int MINUTES_FOR_A_BUILD = 20;
    private static final List<String> AGENT_CLASSES = List.of(
            "CompilerAgent", "CompilerAgent$Transformer", "MethodHook", "Recorder", "ArgumentFiles", "CompilerAgent$1");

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
            CACHE_VARIABLE,
            MINUTES_VARIABLE);

    /** Variables that programs that start others give a new value each time. */
    private static final Pattern IDENTIFIES_A_CALL = Pattern.compile(
            "(?:.*_)?(?:SESSION|INVOCATION|REQUEST|CONVERSATION|CORRELATION|TRACE|SPAN|PROCESS|TASK|THREAD|CALL|RUN)"
                    + "_?U?ID|.*_P?PID|JOURNAL_STREAM");

    /** Maven's scripts take the project's directory from the first two, and npm sets the last. */
    private static final Set<String> VARIABLES_THAT_NAME_THE_PROJECT =
            Set.of("MAVEN_BASEDIR", "MAVEN_PROJECTBASEDIR", "OLDPWD", "INIT_CWD");

    private final BuildTool tool;
    private final Path root;
    private BuildInUse inUse;
    /** The directory that is copied: the workspace, or one around it that its build can use. */
    final Path top;
    /** Where this build and its results are. */
    final Path entry;

    final List<Recording> recordings;
    /** The .java files that the build started with, relative to the top; it wrote any others. */
    final Set<Path> givenFiles;

    private ProjectBuild(
            BuildTool tool, Path root, Path top, Path entry, List<Recording> recordings, Set<Path> givenFiles) {
        this.tool = tool;
        this.root = root;
        this.top = top;
        this.entry = entry;
        this.recordings = recordings;
        this.givenFiles = givenFiles;
    }

    /** The copy of the top directory. It has the same name, which Gradle gives to a project without one. */
    Path copy() {
        return copyIn(entry, top);
    }

    private static Path copyIn(Path entry, Path top) {
        Path name = top.getFileName();
        return entry.resolve("copy").resolve(name == null ? "root" : name.toString());
    }

    BuildTool tool() {
        return tool;
    }

    /** Lets the build be deleted when there are newer ones. */
    @Override
    public void close() throws IOException {
        inUse.close();
    }

    /**
     * The build of a workspace, run now unless an earlier run is certainly still right.
     *
     * @param progress is told when a build starts
     */
    static ProjectBuild of(BuildTool tool, Path root, Consumer<String> progress) throws IOException, BuildProblem {
        synchronized (ONE_AT_A_TIME) {
            return inTurn(tool, root, progress);
        }
    }

    private static ProjectBuild inTurn(BuildTool tool, Path root, Consumer<String> progress)
            throws IOException, BuildProblem {
        Path top = topOf(root);
        ProjectFiles files = ProjectFiles.in(top);
        OutsideFiles.checkThatNoneIsNamed(files);
        Path places = cacheDirectory().resolve("builds").resolve(hash(List.of(root.toString(), tool.name())));
        Files.createDirectories(places);
        // Build tools can resolve links and the short names of Windows, and their paths have to start the same.
        places = places.toRealPath();
        String key = key(files);
        try (FileChannel lockFile =
                        FileChannel.open(places.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var _ = lockFile.lock()) {
            for (Path entry : entries(places)) {
                ProjectBuild build = read(tool, root, top, entry, key, files);
                if (build != null) {
                    build.inUse = BuildInUse.of(entry);
                    return build;
                }
            }
            ProjectBuild build = run(tool, root, top, places, key, files, progress);
            build.inUse = BuildInUse.of(build.entry);
            List<Path> entries = entries(places);
            for (Path old : entries.subList(Math.min(KEPT_BUILDS, entries.size()), entries.size())) {
                BuildInUse.deleteUnlessInUse(old);
            }
            return build;
        }
    }

    /** The latest first. */
    private static List<Path> entries(Path places) throws IOException {
        try (var files = Files.list(places)) {
            return new ArrayList<>(files.filter(Files::isDirectory)
                    .sorted(Comparator.comparing((Path entry) -> entry.toFile().lastModified())
                            .reversed())
                    .toList());
        }
    }

    /** A build can use files of its repository that are outside the workspace, such as a parent pom.xml. */
    private static Path topOf(Path root) {
        for (Path directory = root; directory != null; directory = directory.getParent()) {
            if (Files.exists(directory.resolve(".git"))) {
                return directory;
            }
        }
        Path top = root;
        while (BuildTool.hasABuildFile(top.getParent())) {
            top = top.getParent();
        }
        return top;
    }

    private static Path cacheDirectory() {
        Map<String, String> environment = System.getenv();
        String chosen = System.getProperty("riktig.cache", environment.get(CACHE_VARIABLE));
        if (chosen != null && !chosen.isEmpty()) {
            return Path.of(chosen).toAbsolutePath();
        }
        Path home = Path.of(System.getProperty("user.home"));
        String system = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        Path caches;
        if (system.startsWith("windows")) {
            String local = environment.get("LOCALAPPDATA");
            caches = local == null ? home.resolve("AppData").resolve("Local") : Path.of(local);
        } else if (system.startsWith("mac")) {
            caches = home.resolve("Library").resolve("Caches");
        } else {
            String cache = environment.get("XDG_CACHE_HOME");
            caches = cache == null || cache.isEmpty() ? home.resolve(".cache") : Path.of(cache);
        }
        return caches.resolve("riktig-java");
    }

    /** Everything that decides how the build compiles, but for the libraries, whose files {@link #read} checks. */
    private static String key(ProjectFiles files) throws IOException {
        List<String> parts = new ArrayList<>();
        String version = ProjectBuild.class.getPackage().getImplementationVersion();
        parts.add(version == null ? "unknown" : version);
        parts.add(HexFormat.of().formatHex(ProjectFiles.digest().digest(agentJar())));
        parts.add(files.hashOfInputs());
        for (var variable : new TreeMap<>(System.getenv()).entrySet()) {
            String name = variable.getKey().toUpperCase(Locale.ROOT);
            if (!VOLATILE_VARIABLES.contains(name)
                    && !name.startsWith("CLAUDE")
                    && !(IDENTIFIES_A_CALL.matcher(name).matches() && !files.areToldOf(variable.getKey()))) {
                parts.add(variable.getKey() + "=" + variable.getValue());
            }
        }
        parts.add(System.getProperty("java.home"));
        parts.add(String.valueOf(BuildTool.javaOnThePath()));
        Path home = Path.of(System.getProperty("user.home"));
        List<Path> settings = new ArrayList<>(List.of(
                home.resolve(".m2/settings.xml"),
                home.resolve(".m2/settings-security.xml"),
                home.resolve(".m2/toolchains.xml"),
                home.resolve(".mavenrc"),
                home.resolve(".gradle/gradle.properties"),
                home.resolve(".gradle/init.gradle"),
                home.resolve(".gradle/init.gradle.kts")));
        String gradleHome = System.getenv("GRADLE_USER_HOME");
        Path gradle = gradleHome == null ? home.resolve(".gradle") : Path.of(gradleHome);
        settings.add(gradle.resolve("gradle.properties"));
        settings.add(gradle.resolve("init.gradle"));
        settings.add(gradle.resolve("init.gradle.kts"));
        if (Files.isDirectory(gradle.resolve("init.d"))) {
            try (var scripts = Files.list(gradle.resolve("init.d"))) {
                settings.addAll(scripts.sorted().toList());
            }
        }
        settings.addAll(filesNamedByOptions(files));
        for (Path file : settings) {
            if (Files.isRegularFile(file)) {
                parts.add(file + "="
                        + HexFormat.of().formatHex(ProjectFiles.digest().digest(Files.readAllBytes(file))));
            }
        }
        return hash(parts);
    }

    /** Such as the settings that {@code --settings} in .mvn/maven.config names. */
    private static List<Path> filesNamedByOptions(ProjectFiles files) throws IOException {
        List<String> options = new ArrayList<>();
        for (Path file : files.files) {
            if (file.endsWith(".mvn/maven.config") || file.endsWith(".mvn/jvm.config")) {
                options.add(new String(Files.readAllBytes(files.directory.resolve(file)), StandardCharsets.UTF_8));
            }
        }
        for (String variable : List.of("MAVEN_ARGS", "MAVEN_OPTS", "GRADLE_OPTS")) {
            options.add(System.getenv().getOrDefault(variable, ""));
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

    private static String hash(List<String> parts) {
        MessageDigest digest = ProjectFiles.digest();
        parts.forEach(part -> ProjectFiles.add(digest, part.getBytes(StandardCharsets.UTF_8)));
        return HexFormat.of().formatHex(digest.digest()).substring(0, 24);
    }

    /** An earlier run, or null when it can't be shown to be still right. */
    private static ProjectBuild read(BuildTool tool, Path root, Path top, Path entry, String key, ProjectFiles files)
            throws IOException {
        Path manifest = entry.resolve(MANIFEST);
        if (!Files.isRegularFile(manifest)) {
            return null;
        }
        Map<?, ?> written = (Map<?, ?>) JsonReader.read(Files.readString(manifest));
        if (!key.equals(written.get("key"))) {
            return null;
        }
        Object javaFiles = written.get("javaFiles");
        if (javaFiles != null && !javaFiles.equals(files.hashOfJavaFiles())) {
            return null;
        }
        Object commit = written.get("commit");
        if (commit != null && !commit.equals(commitAndTags(top))) {
            return null;
        }
        for (var library : ((Map<?, ?>) written.get("libraries")).entrySet()) {
            if (!library.getValue().equals(stamp(Path.of((String) library.getKey())))) {
                return null;
            }
        }
        return new ProjectBuild(
                tool, root, top, entry, Recording.readAll(entry.resolve("recordings")), files.javaFiles());
    }

    private static ProjectBuild run(
            BuildTool tool, Path root, Path top, Path places, String key, ProjectFiles files, Consumer<String> progress)
            throws IOException, BuildProblem {
        Path entry = places.resolve(UUID.randomUUID().toString().substring(0, 8));
        Path copy = copyIn(entry, top);
        Path directory = copy.resolve(top.relativize(root));
        Path recordings = entry.resolve("recordings");
        Path log = entry.resolve("build.log");
        boolean succeeded = false;
        Files.createDirectories(entry);
        try {
            Files.write(entry.resolve("agent.jar"), agentJar());
            Files.writeString(entry.resolve(BuildTool.INIT_SCRIPT), BuildTool.initScript(recordings));
            files.copyTo(copy);
            List<BuildTool.Command> commands = tool.commands(directory, copy, entry);
            // The one that succeeded last time comes first, so that a build that needs it does not run twice.
            Path lastSuccess = places.resolve("last-success");
            if (Files.isRegularFile(lastSuccess)) {
                String phase = Files.readString(lastSuccess);
                commands.sort(Comparator.comparing(
                        command -> !command.words().getLast().equals(phase)));
            }
            for (int i = 0; i < commands.size() && !succeeded; i++) {
                if (i > 0) {
                    // What a failed build leaves would make the next one compile only a part.
                    ProjectFiles.deleteRecursively(copy);
                    ProjectFiles.deleteRecursively(recordings);
                    files.copyTo(copy);
                }
                Files.createDirectories(recordings);
                List<String> words = commands.get(i).words();
                progress.accept("Running the " + tool.displayName() + " build of " + root
                        + " in a copy, to learn how its code is compiled (" + words.getLast()
                        + (i > 0 ? ", because the one before failed" : "") + "). Its output goes to " + log + ".");
                succeeded = execute(commands.get(i), entry, recordings, log);
                if (succeeded) {
                    Files.writeString(lastSuccess, commands.get(i).words().getLast());
                }
            }
            if (!succeeded) {
                Path kept = places.resolve("failed-build.log");
                Files.copy(log, kept, StandardCopyOption.REPLACE_EXISTING);
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The " + tool.displayName() + " build failed, so the tool can't learn how the code is compiled."
                                + " It said:\n" + tool.whatWentWrong(linesOf(log)),
                        "Make the build pass first. Its whole output is in " + kept + ".");
            }
            String failure = Recording.failure(recordings);
            if (failure != null) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The tool could not see what the " + tool.displayName() + " build compiles: " + failure,
                        null);
            }
            ProjectBuild build =
                    new ProjectBuild(tool, root, top, entry, Recording.readAll(recordings), files.javaFiles());
            if (build.recordings.isEmpty()) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The " + tool.displayName() + " build compiled no Java code with the JDK's compiler.",
                        null);
            }
            build.checkThatItLeftTheSources(files);
            build.keep(key, files);
            return build;
        } catch (IOException | BuildProblem | RuntimeException e) {
            ProjectFiles.deleteRecursively(entry);
            throw e;
        }
    }

    /**
     * Runs the build again with other texts of some files, and names the first Java file that it then writes in another
     * way, or returns null. A generator can read the project's own code, which only the build itself can tell.
     *
     * @param edited the texts, by file relative to the top
     */
    String fileThatItWouldWriteInAnotherWay(Map<Path, String> edited, Consumer<String> progress)
            throws IOException, BuildProblem {
        synchronized (ONE_AT_A_TIME) {
            Path places = entry.getParent();
            Path other = places.resolve(UUID.randomUUID().toString().substring(0, 8));
            Files.createDirectories(other);
            try (BuildInUse _ = BuildInUse.of(other)) {
                Files.write(other.resolve("agent.jar"), agentJar());
                Path recorded = Files.createDirectories(other.resolve("recordings"));
                Files.writeString(other.resolve(BuildTool.INIT_SCRIPT), BuildTool.initScript(recorded));
                Path otherCopy = copyIn(other, top);
                ProjectFiles.in(top).copyTo(otherCopy);
                for (var file : edited.entrySet()) {
                    Path place = otherCopy.resolve(file.getKey());
                    Files.deleteIfExists(place);
                    Files.writeString(place, file.getValue());
                }
                String phase = Files.readString(places.resolve("last-success"));
                BuildTool.Command command =
                        tool.commands(otherCopy.resolve(top.relativize(root)), otherCopy, other).stream()
                                .filter(each -> each.words().getLast().equals(phase))
                                .findFirst()
                                .orElseThrow(() -> new IOException("The build has no phase " + phase));
                Path log = other.resolve("build.log");
                progress.accept("Running the " + tool.displayName() + " build of " + root
                        + " again with the change, because it writes Java code that could depend on it.");
                if (!execute(command, other, recorded, log)) {
                    throw new BuildProblem(
                            RefusalCodes.WOULD_INTRODUCE_ERRORS,
                            "The " + tool.displayName() + " build would fail after the change. It said:\n"
                                    + tool.whatWentWrong(linesOf(log)),
                            null);
                }
                Map<String, String> before = codeWrittenIn(copy(), recordings);
                Map<String, String> after = codeWrittenIn(otherCopy, Recording.readAll(recorded));
                Set<String> names = new TreeSet<>(before.keySet());
                names.addAll(after.keySet());
                return names.stream()
                        .filter(name -> !Objects.equals(before.get(name), after.get(name)))
                        .findFirst()
                        .orElse(null);
            } finally {
                ProjectFiles.deleteRecursively(other);
            }
        }
    }

    /** The tokens of every Java file that a build compiled and was not given, by its place in the copy. */
    private Map<String, String> codeWrittenIn(Path copy, List<Recording> compilations) throws IOException {
        Map<String, String> code = new TreeMap<>();
        for (Recording recording : compilations) {
            for (String name : recording.files()) {
                Path file = recording.directory().resolve(name).normalize();
                if (file.startsWith(copy)
                        && !givenFiles.contains(copy.relativize(file))
                        && Files.isRegularFile(file)) {
                    String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
                            .replace(copy.toString(), "");
                    // A comment often has the time.
                    code.put(
                            copy.relativize(file).toString().replace('\\', '/'),
                            Processors.withoutItsMaker(Lexer.tokenize(text).stream()
                                    .map(Token::text)
                                    .collect(Collectors.joining(" "))));
                }
            }
        }
        return code;
    }

    private static List<String> linesOf(Path log) throws IOException {
        return new String(Files.readAllBytes(log), StandardCharsets.UTF_8)
                .lines()
                .toList();
    }

    /** Its input is empty, and its output goes to a file: those of this process can be a protocol's. */
    private static boolean execute(BuildTool.Command command, Path entry, Path recordings, Path log)
            throws IOException, BuildProblem {
        ProcessBuilder builder = new ProcessBuilder(command.words())
                .directory(command.directory().toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        Map<String, String> environment = builder.environment();
        String agent = "\"-javaagent:" + entry.resolve("agent.jar") + "=" + recordings + "\"";
        environment.merge("JAVA_TOOL_OPTIONS", agent, (old, added) -> old + " " + added);
        environment.put("GIT_OPTIONAL_LOCKS", "0");
        keepInTheCopy(environment, command.directory(), entry);
        if (environment.getOrDefault("JAVA_HOME", "").isEmpty() && BuildTool.javaOnThePath() == null) {
            // Otherwise the build tool finds the Java that it runs on without this tool.
            environment.put("JAVA_HOME", System.getProperty("java.home"));
        }
        Process process = builder.start();
        process.getOutputStream().close();
        Set<ProcessHandle> started = new HashSet<>();
        long minutes = minutesForABuild();
        long end = System.nanoTime() + TimeUnit.MINUTES.toNanos(minutes);
        try {
            while (System.nanoTime() < end) {
                // A process that outlives the one that started it can't be found by it afterwards.
                process.descendants().forEach(started::add);
                if (process.waitFor(100, TimeUnit.MILLISECONDS)) {
                    return process.exitValue() == 0;
                }
            }
            throw new BuildProblem(
                    RefusalCodes.INPUT_HAS_ERRORS,
                    "The build did not end within " + minutes + " minutes.",
                    "Set the environment variable " + MINUTES_VARIABLE + " to a larger number of minutes.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while the build ran", e);
        } finally {
            started.add(process.toHandle());
            stopAll(started, entry);
        }
    }

    private static long minutesForABuild() throws BuildProblem {
        String given = System.getenv(MINUTES_VARIABLE);
        if (given == null || given.isBlank()) {
            return MINUTES_FOR_A_BUILD;
        }
        if (!given.strip().matches("[1-9]\\d{0,5}")) {
            throw new BuildProblem(
                    RefusalCodes.INPUT_HAS_ERRORS,
                    "The environment variable " + MINUTES_VARIABLE + " is not a number of minutes: " + given,
                    null);
        }
        return Long.parseLong(given.strip());
    }

    /** Stops the processes and all that they started, so that nothing goes on writing into the copy. */
    private static void stopAll(Set<ProcessHandle> started, Path entry) {
        Set<ProcessHandle> all = new HashSet<>(started);
        started.forEach(process -> process.descendants().forEach(all::add));
        ProcessHandle.allProcesses()
                .filter(process -> !process.equals(ProcessHandle.current()) && hasInItsEnvironment(process, entry))
                .forEach(all::add);
        all.forEach(ProcessHandle::destroyForcibly);
        for (ProcessHandle process : all) {
            try {
                process.onExit().get(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException | TimeoutException e) {
                // It is not this program's to stop.
            }
        }
    }

    /** Every process of a build has the path of the agent in its environment, which only Linux shows. */
    private static boolean hasInItsEnvironment(ProcessHandle process, Path entry) {
        Path environment = Path.of("/proc", Long.toString(process.pid()), "environ");
        try {
            return Files.isReadable(environment)
                    && new String(Files.readAllBytes(environment), StandardCharsets.UTF_8)
                            .contains(entry.resolve("agent.jar").toString());
        } catch (IOException e) {
            return false;
        }
    }

    /** Takes away the variables by which the programs of a build find the project instead of the copy. */
    static void keepInTheCopy(Map<String, String> environment, Path directory, Path entry) {
        GitData.isolate(environment, entry);
        environment.keySet().removeIf(name -> VARIABLES_THAT_NAME_THE_PROJECT.contains(name.toUpperCase(Locale.ROOT)));
        environment.computeIfPresent("PWD", (_, _) -> directory.toString());
    }

    /** A build can format or complete its own sources; then what it compiles is not what the workspace holds. */
    private void checkThatItLeftTheSources(ProjectFiles files) throws IOException, BuildProblem {
        for (Path file : files.javaFiles()) {
            if (Files.mismatch(top.resolve(file), copy().resolve(file)) >= 0) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The build changes the source file " + file
                                + " before it compiles it, such as to format it, so what it compiles is not what the"
                                + " workspace holds.",
                        "Run the build in the project, and try again.");
            }
        }
    }

    private void keep(String key, ProjectFiles files) throws IOException {
        Map<String, Object> libraries = new LinkedHashMap<>();
        boolean dependsOnJavaFiles = false;
        boolean canMove = files.namesAVersionThatCanMove();
        try {
            for (Recording recording : recordings) {
                CompilerArguments arguments = new CompilerArguments(recording);
                List<Path> paths = new ArrayList<>(arguments.classPath);
                paths.addAll(arguments.modulePath);
                if (arguments.processorPath != null) {
                    paths.addAll(arguments.processorPath);
                }
                paths.add(arguments.javaHome().resolve("release"));
                for (Path path : new TreeSet<>(paths)) {
                    if (!path.startsWith(entry)) {
                        libraries.put(path.toString(), stamp(path));
                        canMove |= path.toString().contains("SNAPSHOT");
                    }
                }
                // Whatever writes sources or classes may have read the workspace's own code.
                dependsOnJavaFiles |= Processors.areUsedBy(arguments)
                        || arguments.files().stream()
                                .anyMatch(file ->
                                        !file.startsWith(copy()) || !givenFiles.contains(copy().relativize(file)))
                        || paths.stream()
                                .anyMatch(path -> path.startsWith(entry) && ForeignClasses.isAmong(path, this));
            }
        } catch (BuildProblem unsupported) {
            // It is reported when the recordings are used.
            canMove = true;
        }
        Set<String> lookups = Recording.lookups(entry.resolve("recordings"));
        // Without any, this is a Maven or Gradle that does not tell.
        canMove |= lookups.isEmpty();
        for (String lookup : lookups) {
            if (lookup.startsWith(Recorder.READ)) {
                Path file = Path.of(lookup.substring(Recorder.READ.length()));
                if (!file.startsWith(entry)) {
                    libraries.put(file.toString(), stamp(file));
                    canMove |= file.toString().contains("SNAPSHOT");
                }
            } else {
                canMove |= lookup.startsWith(Recorder.ASKED_FOR_VERSIONS);
            }
        }
        if (canMove) {
            // The next build may choose another version of a library.
            return;
        }
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("key", key);
        manifest.put("javaFiles", dependsOnJavaFiles ? files.hashOfJavaFiles() : null);
        manifest.put("commit", canReadTheCommit(files, lookups) ? commitAndTags(top) : null);
        manifest.put("libraries", libraries);
        Files.writeString(entry.resolve(MANIFEST), Json.write(manifest));
    }

    /**
     * Whether what the build compiles can have the commit or a tag in it. Which git data a build reads can't be seen,
     * so this tells it from the plugins that Maven looked up, the build files, and the code that the build wrote.
     */
    private boolean canReadTheCommit(ProjectFiles files, Set<String> lookups) throws IOException {
        if (lookups.stream()
                        .anyMatch(
                                lookup -> PLUGIN_THAT_READS_GIT.matcher(lookup).find())
                || files.someBuildFileMatches(READS_GIT)) {
            return true;
        }
        String commit = commitAndTags(top);
        String abbreviated = commit.substring(0, Math.min(7, commit.length()));
        for (Recording recording : recordings) {
            for (String name : recording.files()) {
                Path file = recording.directory().resolve(name).normalize();
                boolean isWritten = file.startsWith(copy()) && !givenFiles.contains(copy().relativize(file));
                if (isWritten
                        && !abbreviated.isEmpty()
                        && Files.isRegularFile(file)
                        && new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains(abbreviated)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The commit, the branch and the tags, or nothing without git. */
    private static String commitAndTags(Path top) throws IOException {
        if (!Files.exists(top.resolve(".git"))) {
            return "";
        }
        StringBuilder all = new StringBuilder();
        for (List<String> command : List.of(
                List.of("git", "rev-parse", "--verify", "--quiet", "HEAD"),
                List.of("git", "symbolic-ref", "--quiet", "HEAD"),
                List.of("git", "for-each-ref", "refs/tags"))) {
            ProcessBuilder builder =
                    new ProcessBuilder(command).directory(top.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().put("GIT_OPTIONAL_LOCKS", "0");
            try {
                Process git = builder.start();
                git.getOutputStream().close();
                all.append(new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8))
                        .append('\n');
            } catch (IOException noGit) {
                return "";
            }
        }
        return all.toString();
    }

    private static String stamp(Path file) {
        java.io.File path = file.toFile();
        if (path.isDirectory()) {
            // The time of a directory tells nothing about the files below it.
            return "directory " + UUID.randomUUID();
        }
        return path.isFile() ? path.length() + " " + path.lastModified() : "missing";
    }

    /** A jar of the agent alone, which every virtual machine of the build has on its class path. */
    private static byte[] agentJar() throws IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(new Attributes.Name("Premain-Class"), CompilerAgent.class.getName());
        // A build can load a compiler apart from its own classes; every class sees those of the boot class path.
        manifest.getMainAttributes().put(new Attributes.Name("Boot-Class-Path"), "agent.jar");
        try (var jar = new JarOutputStream(bytes)) {
            ZipEntry first = new ZipEntry("META-INF/MANIFEST.MF");
            first.setTime(0);
            jar.putNextEntry(first);
            manifest.write(jar);
            for (String name : AGENT_CLASSES) {
                try (InputStream in = CompilerAgent.class.getResourceAsStream(name + ".class")) {
                    if (in != null) {
                        ZipEntry entry = new ZipEntry(
                                CompilerAgent.class.getPackageName().replace('.', '/') + "/" + name + ".class");
                        entry.setTime(0);
                        jar.putNextEntry(entry);
                        in.transferTo(jar);
                    }
                }
            }
        }
        return bytes.toByteArray();
    }
}
