package io.github.riktigrefactor.java.corpus;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Compiles a program of the corpus and runs it in a JVM of its own, because the programs set system properties, end the
 * process and are looked up by the JDK through the system class loader.
 */
final class ProgramBehavior {
    static final String DOES_NOT_COMPILE = "does not compile";

    private static final Path JAVA_HOME = Path.of(System.getProperty("java.home"));
    private static final int LONGEST_OUTPUT = 4000;

    /** The exit code and what the program prints, without the lines of stack traces, which show line numbers. */
    static String of(AttackProgram program, Path project) throws IOException, InterruptedException {
        List<Path> classes;
        String errors;
        if (program.hasFile("pom.xml")) {
            errors = build(project, "mvn", "--batch-mode", "--no-transfer-progress", "--quiet", "package");
            classes = outputs(project, "target/classes");
        } else if (program.hasFile("settings.gradle")) {
            errors = build(project, "gradle", "--quiet", "--no-daemon", "classes");
            classes = outputs(project, "build/classes/java/main");
        } else {
            Path output = project.resolveSibling(project.getFileName() + ".classes");
            CorpusTests.delete(output);
            Files.createDirectories(output);
            errors = compile(program, project, output);
            classes = List.of(output);
        }
        if (errors != null) {
            return DOES_NOT_COMPILE + "\n" + errors.replace(project.toString(), "");
        }
        String classPath = classes.stream().map(Path::toString).collect(Collectors.joining(java.io.File.pathSeparator));
        List<String> command = new ArrayList<>(List.of(
                JAVA_HOME.resolve("bin/java").toString(), "-XX:TieredStopAtLevel=1", "-Djava.awt.headless=true"));
        String module = "module:";
        command.addAll(
                program.mainClass().startsWith(module)
                        ? List.of("-p", classPath, "-m", program.mainClass().substring(module.length()))
                        : List.of("-cp", classPath, program.mainClass()));
        return run(project, 60, command);
    }

    private static String compile(AttackProgram program, Path project, Path output) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        var errors = new StringWriter();
        try (var files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            List<Path> sources = new ArrayList<>();
            for (Path file : filesIn(project)) {
                if (file.toString().endsWith(".java")) {
                    sources.add(file);
                } else {
                    String resource = project.relativize(file)
                            .toString()
                            .replace('\\', '/')
                            .replaceFirst("^(src/main/resources/|src/main/java/|src/)", "");
                    Files.createDirectories(output.resolve(resource).getParent());
                    Files.copy(file, output.resolve(resource));
                }
            }
            List<String> options = new ArrayList<>(List.of("-d", output.toString(), "-cp", "", "-nowarn"));
            options.addAll(program.compilerOptions());
            boolean compiled = compiler.getTask(
                            errors, files, null, options, null, files.getJavaFileObjectsFromPaths(sources))
                    .call();
            return compiled ? null : errors.toString();
        }
    }

    private static String build(Path project, String... command) throws IOException, InterruptedException {
        String result = run(project, 600, List.of(command));
        return result.startsWith("exit code 0\n") ? null : result;
    }

    /** The class files of each module; that of the program, {@code app}, comes first where packages are split. */
    private static List<Path> outputs(Path project, String output) throws IOException {
        try (Stream<Path> modules = Files.list(project)) {
            return Stream.concat(Stream.of(project), modules)
                    .map(module -> module.resolve(output))
                    .filter(Files::isDirectory)
                    .sorted(Comparator.comparing((Path classes) -> !classes.startsWith(project.resolve("app")))
                            .thenComparing(Comparator.naturalOrder()))
                    .toList();
        }
    }

    static List<Path> filesIn(Path directory) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static String run(Path directory, int seconds, List<String> command)
            throws IOException, InterruptedException {
        Path out = Files.createTempFile(directory.getParent(), "out", ".txt");
        Path err = Files.createTempFile(directory.getParent(), "err", ".txt");
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(directory.toFile())
                .redirectOutput(out.toFile())
                .redirectError(err.toFile());
        builder.environment().put("JAVA_HOME", JAVA_HOME.toString());
        if (command.getFirst().startsWith(JAVA_HOME.toString())) {
            // The JVM prints them, and the programs see what they set.
            builder.environment().keySet().removeAll(List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"));
        }
        Process process = builder.start();
        process.getOutputStream().close();
        boolean ended = process.waitFor(seconds, TimeUnit.SECONDS);
        if (!ended) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly().waitFor();
        }
        String result = (ended ? "exit code " + process.exitValue() : "did not end in " + seconds + " seconds") + "\n"
                + textOf(out) + "--stderr--\n" + textOf(err);
        Files.delete(out);
        Files.delete(err);
        return result;
    }

    private static String textOf(Path output) throws IOException {
        String text = new String(Files.readAllBytes(output), StandardCharsets.UTF_8)
                .lines()
                .filter(line -> !line.startsWith("\tat ") && !line.startsWith("Picked up "))
                .map(line -> line + "\n")
                .collect(Collectors.joining());
        return text.length() <= LONGEST_OUTPUT
                ? text
                : text.substring(0, LONGEST_OUTPUT) + "... " + text.hashCode() + "\n";
    }

    private ProgramBehavior() {}
}
