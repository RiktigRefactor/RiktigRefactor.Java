package io.github.riktigrefactor.java.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.approvaltests.Approvals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class DoctorTests {
    @TempDir
    Path root;

    private Path workspace;
    private Path home;
    private Path currentDirectory;
    private final Map<String, String> environment = new HashMap<>();
    private boolean gitIsOnPath = true;
    private String toolVersion = "0.0.0";
    private NewerVersion.Registry registry = (url, name) -> Map.of("latest", "0.0.1");

    private record Result(int exitCode, String out, String err) {}

    @BeforeEach
    void createDirectories() throws IOException {
        workspace = Files.createDirectories(root.resolve("workspace"));
        home = Files.createDirectories(root.resolve("home"));
        currentDirectory = Files.createDirectories(root.resolve("elsewhere"));
        Files.writeString(workspace.resolve("Program.java"), "public class Program {}\n");
    }

    private Result doctor(String... args) {
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();
        var surroundings =
                new Doctor.Surroundings(toolVersion, environment, currentDirectory, home, registry, () -> gitIsOnPath);
        String[] command = new String[args.length + 1];
        command[0] = "doctor";
        System.arraycopy(args, 0, command, 1, args.length);
        int exitCode = Main.run(
                command,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                surroundings);
        return new Result(exitCode, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private String stable(String output) {
        return output.replace("\r\n", "\n")
                .replace(Main.osDescription(), "OS")
                .replace(Main.runtimeDescription(), "RUNTIME")
                .replace(root.toString().replace('\\', '/'), "ROOT")
                .replace(root.toString(), "ROOT")
                .replace("ROOT\\", "ROOT/")
                .replace('\\', '/');
    }

    private void verify(Result result) {
        assertEquals("", result.err());
        Approvals.verify("exit code: " + result.exitCode() + "\n\n" + stable(result.out()));
    }

    private JsonNode json(Result result) throws IOException {
        return new ObjectMapper().readTree(result.out());
    }

    private Path installSkillIn(Path claudeDirectory) throws IOException {
        Path skill = claudeDirectory.resolve("skills/riktig-java/SKILL.md");
        Files.createDirectories(skill.getParent());
        return Files.writeString(skill, "---\nname: riktig-java\n---\n");
    }

    @Test
    void withoutAWorkspaceItSkipsTheWorkspaceAndGitChecks() {
        Result result = doctor();
        assertEquals(0, result.exitCode());
        verify(result);
    }

    @Test
    void aWorkspaceThatLoads() throws IOException {
        Files.createDirectories(workspace.resolve(".git"));
        verify(doctor("--workspace", workspace.toString()));
    }

    @Test
    void aRelativeWorkspaceIsRelativeToTheCurrentDirectory() throws IOException {
        currentDirectory = root;
        Result result = doctor("--workspace", "workspace");
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("Workspace: loaded"), result.out());
    }

    @Test
    void aBuildFileNamesItsDirectoryAsTheWorkspace() throws IOException {
        Path sample = Path.of("src/test/builds/maven-processor");
        Files.copy(sample.resolve("pom.xml"), workspace.resolve("pom.xml"));
        Path source = Files.createDirectories(workspace.resolve("src/main/java/zoo"));
        Files.copy(sample.resolve("src/main/java/zoo/Animal.java"), source.resolve("Animal.java"));
        System.setProperty("riktig.cache", root.resolve("cache").toString());
        Result result;
        try {
            result = doctor("--workspace", workspace.resolve("pom.xml").toString());
        } finally {
            System.clearProperty("riktig.cache");
        }
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("as its Maven build compiles it: target/classes (1)"), result.out());
        assertTrue(result.err().startsWith("Running the Maven build of "), result.err());
    }

    @Test
    void aWorkspaceThatDoesNotExistExitsWithAnErrorStatus() {
        Result result = doctor("--workspace", root.resolve("missing").toString());
        assertEquals(2, result.exitCode());
        verify(result);
    }

    @Test
    void aWorkspaceWithoutJavaFilesDoesNotLoad() throws IOException {
        Files.delete(workspace.resolve("Program.java"));
        Result result = doctor("--workspace", workspace.toString());
        assertEquals(2, result.exitCode());
        assertTrue(result.out().contains("Workspace: does-not-load - no .java files in "), result.out());
    }

    @Test
    void aWorkspaceOutsideAGitRepositoryIsReportedButStillSucceeds() {
        Result result = doctor("--workspace", workspace.toString());
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("Git: not-a-repository - "), result.out());
    }

    @Test
    void missingGitIsReportedButStillSucceeds() throws IOException {
        Files.createDirectories(workspace.resolve(".git"));
        gitIsOnPath = false;
        Result result = doctor("--workspace", workspace.toString());
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("Git: git-not-found - "), result.out());
    }

    @Test
    void aWorkspaceInsideARepositoryFindsItFromASubdirectory() throws IOException {
        Files.createDirectories(root.resolve(".git"));
        Result result = doctor("--workspace", workspace.toString());
        assertTrue(result.out().contains("Git: ok - "), result.out());
    }

    @Test
    void outsideClaudeCodeTheSkillCheckIsSkipped() throws IOException {
        installSkillIn(currentDirectory.resolve(".claude"));
        Result result = doctor();
        assertTrue(result.out().contains("Skill: skipped - "), result.out());
    }

    @Test
    void claudeCodeSetToAnotherValueIsNotClaudeCode() {
        environment.put("CLAUDECODE", "0");
        assertTrue(doctor().out().contains("Skill: skipped - "));
    }

    @Test
    void underClaudeCodeWithoutASkillItSuggestsInstall() {
        environment.put("CLAUDECODE", "1");
        Result result = doctor();
        assertEquals(0, result.exitCode());
        assertTrue(result.out().contains("Skill: not-found - "), result.out());
        assertTrue(result.out().contains("run: riktig-java install"), result.out());
    }

    @Test
    void underClaudeCodeItFindsTheSkillInTheHomeDirectory() throws IOException {
        environment.put("CLAUDECODE", "1");
        installSkillIn(home.resolve(".claude"));
        verify(doctor());
    }

    @Test
    void underClaudeCodeItFindsTheSkillInClaudeConfigDir() throws IOException {
        environment.put("CLAUDECODE", "1");
        Path configDirectory = root.resolve("config");
        environment.put("CLAUDE_CONFIG_DIR", configDirectory.toString());
        installSkillIn(home.resolve(".claude"));
        installSkillIn(configDirectory);
        Result result = doctor("--json");
        JsonNode locations = json(result).at("/skill/locations");
        assertEquals(1, locations.size());
        assertEquals(
                configDirectory.resolve("skills/riktig-java/SKILL.md").toString(),
                locations.get(0).asString());
    }

    @Test
    void underClaudeCodeItLooksInEachParentUpToTheGitRepositoryRoot() throws IOException {
        environment.put("CLAUDECODE", "1");
        Path repository = Files.createDirectories(root.resolve("repo"));
        Files.createDirectories(repository.resolve(".git"));
        currentDirectory = Files.createDirectories(repository.resolve("a/b"));
        installSkillIn(repository.resolve("a/.claude"));
        installSkillIn(repository.resolve(".claude"));
        installSkillIn(root.resolve(".claude"));
        JsonNode locations = json(doctor("--json")).at("/skill/locations");
        assertEquals(2, locations.size());
        assertEquals(
                repository.resolve("a/.claude/skills/riktig-java/SKILL.md").toString(),
                locations.get(0).asString());
        assertEquals(
                repository.resolve(".claude/skills/riktig-java/SKILL.md").toString(),
                locations.get(1).asString());
    }

    @Test
    void aNewerVersionOnNpmIsReportedButStillSucceeds() {
        toolVersion = "0.1.1";
        registry = (url, name) -> Map.of("latest", "0.2.0");
        Result result = doctor();
        assertEquals(0, result.exitCode());
        verify(result);
    }

    @Test
    void anUnreachableRegistryIsReportedButStillSucceeds() {
        toolVersion = "0.1.1";
        registry = (url, name) -> {
            throw new IOException("connection refused");
        };
        Result result = doctor();
        assertEquals(0, result.exitCode());
        assertTrue(
                result.out()
                        .contains(
                                "Newer version: error - could not ask https://registry.npmjs.org/: connection refused"),
                result.out());
    }

    @Test
    void theNewerVersionCheckIsSkippedForABuildFromSource() {
        Result result = doctor();
        assertTrue(result.out().contains("Newer version: skipped - not checked, because this is a build from source"));
    }

    @Test
    void jsonHasAnEntryPerCheck() throws IOException {
        Files.createDirectories(workspace.resolve(".git"));
        Result result = doctor("--workspace", workspace.toString(), "--json");
        assertEquals(0, result.exitCode());
        JsonNode json = json(result);
        assertEquals("riktig-java", json.at("/tool/name").asString());
        assertEquals("loaded", json.at("/workspace/status").asString());
        assertEquals("rename", json.at("/refactorings/0/name").asString());
        assertEquals(true, json.at("/refactorings/0/experimental").asBoolean());
        assertEquals("ok", json.at("/git/status").asString());
        assertEquals("skipped", json.at("/skill/status").asString());
    }

    @Test
    void jsonReportsAWorkspaceThatDoesNotLoadWithTheExitCode() throws IOException {
        Result result = doctor("--workspace", root.resolve("missing").toString(), "--json");
        assertEquals(2, result.exitCode());
        assertEquals("not-found", json(result).at("/workspace/status").asString());
    }

    @Test
    void unexpectedOptionsAreAUsageError() {
        Result result = doctor("--apply");
        assertEquals(2, result.exitCode());
        assertTrue(result.err().startsWith("doctor takes only --workspace and --json"), result.err());
    }

    @Test
    void helpListsDoctor() {
        var out = new ByteArrayOutputStream();
        Main.run(new String[] {"--help"}, new PrintStream(out), new PrintStream(out));
        assertTrue(out.toString().contains("riktig-java doctor [--workspace DIR] [--json]"));
    }

    // NewerVersion

    private static NewerVersion.Result check(String installed, Map<String, String> tags) {
        return NewerVersion.check(installed, Map.of(), (url, name) -> tags);
    }

    @Test
    void aNewerLatestIsReported() {
        NewerVersion.Result result = check("0.1.1", Map.of("latest", "0.2.0"));
        assertEquals("newer-available", result.status());
        assertEquals(
                "0.2.0 is available; this is 0.1.1. Update with: npm install --global riktig-java@latest",
                result.message());
    }

    @Test
    void theSameLatestIsUpToDate() {
        assertEquals("up-to-date", check("0.2.0", Map.of("latest", "0.2.0")).status());
    }

    @Test
    void aPrereleaseComparesWithLatestAndNextAndNamesTheNewer() {
        NewerVersion.Result result = check("0.2.0-preview.3", Map.of("latest", "0.2.0", "next", "0.3.0-preview.1"));
        assertEquals("0.3.0-preview.1", result.newerVersion());
    }

    @Test
    void aReleaseDoesNotCompareWithNext() {
        assertEquals(
                "up-to-date",
                check("0.2.0", Map.of("latest", "0.2.0", "next", "0.3.0-preview.1"))
                        .status());
    }

    @Test
    void aRegistryErrorIsReportedNotHidden() {
        NewerVersion.Result result = NewerVersion.check("0.1.1", Map.of(), (url, name) -> {
            throw new IOException("connection refused");
        });
        assertEquals("error", result.status());
        assertEquals("could not ask https://registry.npmjs.org/: connection refused", result.message());
    }

    @Test
    void theRegistryIsNpmConfigRegistryWhenSet() {
        var asked = new String[1];
        NewerVersion.check("0.1.1", Map.of("npm_config_registry", "https://registry.example/"), (url, name) -> {
            asked[0] = url + name;
            return Map.of();
        });
        assertEquals("https://registry.example/riktig-java", asked[0]);
    }

    @Test
    void itSkipsTheCheckUnderTheSameConditionsAsTheNotice() {
        for (String variable : new String[] {"CI", "NO_UPDATE_NOTIFIER", "RIKTIG_NO_UPDATE_CHECK"}) {
            NewerVersion.Result result = NewerVersion.check("0.1.1", Map.of(variable, ""), (url, name) -> {
                throw new AssertionError("asked the registry");
            });
            assertEquals("skipped", result.status(), variable);
        }
        assertEquals("skipped", check("0.0.0", Map.of()).status());
    }
}
