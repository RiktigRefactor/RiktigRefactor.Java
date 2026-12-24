package io.github.riktigrefactor.java.cli;

import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Refactoring;
import io.github.riktigrefactor.java.Workspace;
import io.github.riktigrefactor.java.build.BuildProblem;
import io.github.riktigrefactor.java.build.BuiltWorkspace;
import io.github.riktigrefactor.java.protocol.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;

/** The {@code doctor} command: reports whether the tool can refactor in a workspace. It changes nothing. */
final class Doctor {
    /** Whether the {@code git} program can be run. */
    interface GitProgram {
        boolean isOnPath();
    }

    /** Everything doctor reads from outside the workspace, so tests can control it. */
    record Surroundings(
            String toolVersion,
            Map<String, String> environment,
            Path currentDirectory,
            Path homeDirectory,
            NewerVersion.Registry registry,
            GitProgram git) {
        static Surroundings real() {
            return new Surroundings(
                    Main.toolVersion(),
                    System.getenv(),
                    Path.of("").toAbsolutePath(),
                    Path.of(System.getProperty("user.home")),
                    NewerVersion.npmRegistry(),
                    Doctor::gitIsOnPath);
        }
    }

    static final int WORKSPACE_DOES_NOT_LOAD = 2;

    private static final String SKILL_PATH = "skills/" + Main.TOOL_NAME + "/SKILL.md";

    private final Surroundings surroundings;
    private final java.io.PrintStream err;
    private final List<String> text = new ArrayList<>();
    private final Map<String, Object> json = new LinkedHashMap<>();

    private Doctor(Surroundings surroundings, java.io.PrintStream err) {
        this.surroundings = surroundings;
        this.err = err;
    }

    /** Prints the report and returns the exit code: 0, or {@link #WORKSPACE_DOES_NOT_LOAD}. */
    static int run(
            String workspaceOption,
            boolean asJson,
            Surroundings surroundings,
            java.io.PrintStream out,
            java.io.PrintStream err) {
        Doctor doctor = new Doctor(surroundings, err);
        doctor.reportTool();
        doctor.reportNewerVersion();
        boolean loads = doctor.reportWorkspace(workspaceOption);
        doctor.reportRefactorings();
        doctor.reportGit(workspaceOption);
        doctor.reportSkill();
        if (asJson) {
            out.println(Json.write(doctor.json));
        } else {
            doctor.text.forEach(out::println);
        }
        return loads ? Main.SUCCESS : WORKSPACE_DOES_NOT_LOAD;
    }

    private void reportTool() {
        String version = surroundings.toolVersion();
        String os = Main.osDescription();
        String runtime = Main.runtimeDescription();
        text.add("Tool: " + Main.TOOL_NAME + " " + version);
        text.add("  OS: " + os);
        text.add("  Runtime: " + runtime);
        json.put("tool", mapOf("name", Main.TOOL_NAME, "version", version, "os", os, "runtime", runtime));
    }

    private void reportNewerVersion() {
        NewerVersion.Result result =
                NewerVersion.check(surroundings.toolVersion(), surroundings.environment(), surroundings.registry());
        text.add("Newer version: " + result.status() + " - " + result.message());
        json.put(
                "newerVersion",
                mapOf("status", result.status(), "message", result.message(), "newerVersion", result.newerVersion()));
    }

    private boolean reportWorkspace(String workspaceOption) {
        if (workspaceOption == null) {
            text.add("Workspace: skipped - no --workspace given");
            json.put("workspace", mapOf("status", "skipped", "message", "no --workspace given"));
            return true;
        }
        Path path = surroundings.currentDirectory().resolve(workspaceOption).normalize();
        String status;
        String message;
        String refusalCode = null;
        int javaFiles = 0;
        if (!Files.exists(path)) {
            status = "not-found";
            message = path + " does not exist. A refactoring would exit with an error (2); it has no refusal code.";
        } else if (ToolProvider.getSystemJavaCompiler() == null) {
            status = "does-not-load";
            message = "this Java runtime has no compiler (jdk.compiler); run the tool on a JDK, not a JRE";
        } else {
            Path root = path;
            String how = ", compiled together by the JDK compiler of " + Main.runtimeDescription()
                    + "; it has no Maven or Gradle build";
            String problem;
            try {
                Workspace workspace = Workspace.load(path);
                javaFiles = workspace.sources().size();
                root = workspace.root();
                problem = javaFiles == 0 ? "no .java files in " + path : null;
                if (problem == null) {
                    try (BuiltWorkspace built = BuiltWorkspace.open(
                            path, root, workspace.sources(), err::println)) {
                        how = built == null ? how : describe(built);
                    }
                }
            } catch (BuildProblem e) {
                problem = e.getMessage().replaceFirst("\\.$", "");
                refusalCode = e.code();
            } catch (IOException e) {
                problem = "could not read " + path;
            } catch (InputException e) {
                problem = e.getMessage().replaceFirst("\\.$", "");
            }
            if (problem == null) {
                status = "loaded";
                message = "loaded " + javaFiles + " .java file" + (javaFiles == 1 ? "" : "s") + " from " + root + how;
            } else {
                status = "does-not-load";
                message = problem
                        + (refusalCode == null
                                ? ". A refactoring would exit with an error (2); it has no refusal code."
                                : ". A refactoring would be refused with " + refusalCode + ".");
            }
        }
        text.add("Workspace: " + status + " - " + message);
        json.put("workspace", mapOf("status", status, "message", message, "refusalCode", refusalCode));
        return "loaded".equals(status);
    }

    private static String describe(BuiltWorkspace built) {
        return ", as its " + built.tool() + " build compiles it: "
                + built.parts().entrySet().stream()
                        .map(part -> part.getKey() + " (" + part.getValue() + ")")
                        .collect(Collectors.joining(", "));
    }

    private void reportRefactorings() {
        text.add("Refactorings:");
        List<Object> refactorings = new ArrayList<>();
        for (Refactoring refactoring : Refactoring.values()) {
            String name = refactoring.commandName();
            text.add("  " + name + " (experimental: needs --experimental)");
            refactorings.add(mapOf("name", name, "experimental", true));
        }
        json.put("refactorings", refactorings);
    }

    private void reportGit(String workspaceOption) {
        if (workspaceOption == null) {
            text.add("Git: skipped - no --workspace given");
            json.put("git", mapOf("status", "skipped", "message", "no --workspace given"));
            return;
        }
        boolean onPath = surroundings.git().isOnPath();
        Path repository = repositoryRoot(
                surroundings.currentDirectory().resolve(workspaceOption).normalize());
        String status;
        String message;
        if (!onPath) {
            status = "git-not-found";
            message = "git is not on the path; --commit needs it";
        } else if (repository == null) {
            status = "not-a-repository";
            message = "the workspace is not in a git repository; --commit needs one";
        } else {
            status = "ok";
            message = "git is on the path and the workspace is in the repository at " + repository;
        }
        text.add("Git: " + status + " - " + message);
        json.put(
                "git",
                mapOf(
                        "status",
                        status,
                        "message",
                        message,
                        "gitOnPath",
                        onPath,
                        "repository",
                        repository == null ? null : repository.toString()));
    }

    private void reportSkill() {
        if (!"1".equals(surroundings.environment().get("CLAUDECODE"))) {
            String message = "not checked, because this is not running under Claude Code (CLAUDECODE is not 1)";
            text.add("Skill: skipped - " + message);
            json.put("skill", mapOf("status", "skipped", "message", message));
            return;
        }
        List<Path> places = new ArrayList<>();
        Path repository = repositoryRoot(surroundings.currentDirectory());
        for (Path directory = surroundings.currentDirectory(); directory != null; directory = directory.getParent()) {
            places.add(directory.resolve(".claude"));
            if (repository == null || directory.equals(repository)) {
                break;
            }
        }
        String configDirectory = surroundings.environment().get("CLAUDE_CONFIG_DIR");
        places.add(
                configDirectory == null || configDirectory.isEmpty()
                        ? surroundings.homeDirectory().resolve(".claude")
                        : surroundings.currentDirectory().resolve(configDirectory));
        List<Object> found = new ArrayList<>();
        for (Path place : places.stream().distinct().toList()) {
            Path skill = place.resolve(SKILL_PATH);
            if (Files.isRegularFile(skill)) {
                found.add(skill.toString());
            }
        }
        if (found.isEmpty()) {
            String message = "Claude Code may still have the skill from a place doctor cannot see, such as a plugin."
                    + " To install it, run: " + Main.TOOL_NAME + " install";
            text.add("Skill: not-found - " + message);
            json.put("skill", mapOf("status", "not-found", "message", message, "locations", found));
        } else {
            text.add("Skill: found");
            found.forEach(location -> text.add("  " + location));
            json.put("skill", mapOf("status", "found", "locations", found));
        }
    }

    private static Path repositoryRoot(Path start) {
        for (Path directory = Files.isDirectory(start) ? start : start.getParent();
                directory != null;
                directory = directory.getParent()) {
            if (Files.exists(directory.resolve(".git"))) {
                return directory;
            }
        }
        return null;
    }

    private static boolean gitIsOnPath() {
        try {
            Process process = new ProcessBuilder("git", "--version")
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static Map<String, Object> mapOf(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return map;
    }
}
