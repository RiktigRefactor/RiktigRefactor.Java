package io.github.riktigrefactor.java.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** {@code --commit} (the specification's commit-message-generation.md, "Committing"), in real git repositories. */
// On another thread, so that a git that hangs fails the test instead of the whole build.
@Timeout(value = 3, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class CommitTests {
    private static final String ORDER = """
            class Order {
                static int total(int price) {
                    int count = price + 1;
                    return count;
                }
            }
            """;
    private static final String RENAMED = ORDER.replace("count", "sum");
    private static final String SUBJECT = ". r Rename `Order.total.count` -> `Order.total.sum`";

    @TempDir
    Path temporary;

    private Path repository;

    @BeforeEach
    void createRepository() throws IOException {
        repository = temporary.resolve("a repository");
        initialize(repository);
        write(repository, "Order.java", ORDER);
        write(repository, "notes.txt", "committed\n");
        commitAll(repository, "first");
    }

    @Test
    void appliesTheChangeAndCommitsItWithTheGeneratedMessage() throws IOException {
        Result result = rename(repository);

        assertEquals(0, result.exitCode(), result.out());
        assertEquals(RENAMED, read(repository, "Order.java"));
        assertEquals("Order.java", committedFiles(repository));
        assertEquals("", status(repository));
        assertEquals("""
                . r Rename `Order.total.count` -> `Order.total.sum`

                Behavior-preserving Rename.

                Refactor: rename java Order.java:3:13 {"newName":"sum"}
                Refactor-Tool: riktig-java unknown""", git(repository, "log", "-1", "--format=%B").strip());
        assertTrue(result.out().replace("\r\n", "\n").contains(SUBJECT + "\n\nBehavior-preserving"), result.out());
    }

    @Test
    void leavesOtherStagedUnstagedAndUntrackedChangesAsTheyWere() throws IOException {
        write(repository, "staged.txt", "x\n");
        git(repository, "add", "staged.txt");
        write(repository, "notes.txt", "changed\n");
        write(repository, "untracked.txt", "x\n");

        assertEquals(0, rename(repository).exitCode());

        assertEquals("Order.java", committedFiles(repository));
        assertEquals(" M notes.txt\nA  staged.txt\n?? untracked.txt\n", status(repository));
    }

    @Test
    void isRefusedWhenTheFileToEditHasAnUnstagedChange() throws IOException {
        write(repository, "Order.java", ORDER + "// mine\n");

        assertRefused("uncommitted-changes", "Order.java");
    }

    @Test
    void isRefusedWhenTheFileToEditHasAStagedChange() throws IOException {
        write(repository, "Order.java", ORDER + "// mine\n");
        git(repository, "add", "Order.java");

        assertRefused("uncommitted-changes", "Order.java");
    }

    @Test
    void isRefusedWhenTheFileToEditIsNotTracked() throws IOException {
        git(repository, "rm", "-q", "--cached", "Order.java");
        git(repository, "commit", "-q", "-m", "untrack");

        assertRefused("uncommitted-changes", "Order.java");
    }

    @Test
    void isRefusedWhenTheFileToEditIsIgnored() throws IOException {
        git(repository, "rm", "-q", "--cached", "Order.java");
        write(repository, ".gitignore", "Order.java\n");
        commitAll(repository, "ignore");

        assertRefused("uncommitted-changes", "Order.java");
    }

    @Test
    void isRefusedWhenGitWasToldToAssumeThatTheFileToEditIsUnchanged() throws IOException {
        git(repository, "update-index", "--assume-unchanged", "Order.java");
        write(repository, "Order.java", ORDER + "// mine\n");

        assertRefused("uncommitted-changes", "Order.java");
    }

    @Test
    void isRefusedWhenAnotherJavaFileIsNotTracked() throws IOException {
        write(repository, "Other.java", "class Other {}\n");

        assertRefused("uncommitted-changes", "Other.java");
    }

    @Test
    void isRefusedWhenAnotherJavaFileIsDeleted() throws IOException {
        write(repository, "Other.java", "class Other {}\n");
        commitAll(repository, "other");
        Files.delete(repository.resolve("Other.java"));

        assertRefused("uncommitted-changes", "Other.java");
    }

    @Test
    void isRefusedWhenAConfigurationFileHasAChange() throws IOException {
        write(repository, "beans.xml", "<beans/>\n");

        assertRefused("uncommitted-changes", "beans.xml");
    }

    @Test
    void ignoredFilesAndFilesThatTheToolDoesNotReadDoNotStopIt() throws IOException {
        write(repository, ".gitignore", "Generated.java\n");
        commitAll(repository, "ignore");
        write(repository, "Generated.java", "class Generated {}\n");
        write(repository, "data.csv", "1\n");

        Result result = rename(repository);

        assertEquals(0, result.exitCode(), result.out());
        assertEquals("Order.java", committedFiles(repository));
    }

    @Test
    void isRefusedOutsideAGitRepository() throws IOException {
        Path directory = temporary.resolve("plain");
        write(directory, "Order.java", ORDER);

        Result result = rename(directory);

        assertEquals(1, result.exitCode(), result.out());
        assertTrue(result.out().contains("Refused (not-a-git-repository)"), result.out());
        assertEquals(ORDER, read(directory, "Order.java"));
    }

    @Test
    void isRefusedWhileAMergeIsInProgress() throws IOException {
        startAndResolve("merge");

        assertRefused("uncommitted-changes", "A merge is in progress");
    }

    @Test
    void isRefusedWhileACherryPickIsInProgress() throws IOException {
        startAndResolve("cherry-pick");

        assertRefused("uncommitted-changes", "A cherry-pick is in progress");
    }

    @Test
    void isRefusedWhileARevertIsInProgress() throws IOException {
        write(repository, "notes.txt", "second\n");
        commitAll(repository, "second");
        write(repository, "notes.txt", "third\n");
        commitAll(repository, "third");
        gitThatFails(repository, "revert", "--no-edit", "HEAD~1");
        write(repository, "notes.txt", "resolved\n");
        git(repository, "add", "notes.txt");

        assertRefused("uncommitted-changes", "A revert is in progress");
    }

    @Test
    void commitsOnADetachedHead() throws IOException {
        git(repository, "checkout", "-q", "--detach");

        assertEquals(0, rename(repository).exitCode());

        assertEquals(SUBJECT, lastSubject(repository));
        assertEquals(
                "first", git(repository, "log", "-1", "--format=%s", "main").strip());
    }

    @Test
    void commitsInARebaseThatStoppedToEditACommit() throws IOException {
        write(repository, "notes.txt", "second\n");
        commitAll(repository, "second");
        git(repository, "-c", "sequence.editor=sed -i.bak s/^pick/edit/", "rebase", "-q", "-i", "HEAD~1");

        Result result = rename(repository);

        assertEquals(0, result.exitCode(), result.out());
        assertEquals(SUBJECT, lastSubject(repository));
    }

    @Test
    void worksInAWorkspaceBelowTheRootWithSpacesAndNonAsciiNames() throws IOException {
        Path workspace = repository.resolve("a b/räkna");
        write(workspace, "blå [1].java", ORDER);
        Files.delete(repository.resolve("Order.java"));
        commitAll(repository, "move");
        write(repository, "staged.txt", "x\n");
        git(repository, "add", "staged.txt");

        Result result = rename(workspace, "blå [1].java");

        assertEquals(0, result.exitCode(), result.out());
        assertEquals("a b/räkna/blå [1].java", committedFiles(repository));
        assertEquals("A  staged.txt\n", status(repository));
    }

    @Test
    void keepsWindowsLineEndingsAlsoWhereGitConvertsThem() throws IOException {
        git(repository, "config", "core.autocrlf", "true");
        String windows = ORDER.replace("\n", "\r\n");
        write(repository, "Order.java", windows);
        git(repository, "add", "--renormalize", ".");

        Result result = rename(repository);

        assertEquals(0, result.exitCode(), result.out());
        assertEquals(windows.replace("count", "sum"), read(repository, "Order.java"));
        assertEquals(RENAMED, git(repository, "show", "HEAD:Order.java"));
        assertEquals("", status(repository));
    }

    @Test
    void worksInALinkedWorktree() throws IOException {
        Path worktree = temporary.resolve("tree");
        git(repository, "worktree", "add", "-q", "-b", "other", worktree.toString());

        Result result = rename(worktree);

        assertEquals(0, result.exitCode(), result.out());
        assertEquals(SUBJECT, lastSubject(worktree));
        assertEquals("first", lastSubject(repository));
    }

    @Test
    void commitsInTheSubmoduleThatTheWorkspaceIs() throws IOException {
        addSubmodule("library");

        Result result = rename(repository.resolve("library"));

        assertEquals(0, result.exitCode(), result.out());
        assertEquals(SUBJECT, lastSubject(repository.resolve("library")));
        assertEquals("submodule", lastSubject(repository));
    }

    @Test
    void isRefusedWhenTheFileToEditIsInASubmoduleOfTheWorkspace() throws IOException {
        Files.delete(repository.resolve("Order.java"));
        commitAll(repository, "remove");
        addSubmodule("library");

        Result result = rename(repository, "library/Order.java");

        assertEquals(1, result.exitCode(), result.out());
        assertTrue(result.out().contains("Refused (uncommitted-changes)"), result.out());
        assertEquals(ORDER, read(repository, "library/Order.java"));
    }

    @Test
    void aHookThatRejectsTheCommitLeavesTheChangeAppliedAndStaged() throws IOException {
        addPreCommitHook("echo hook says no >&2\nexit 1");

        assertCommitFailed("hook says no");
    }

    @Test
    void aCommitThatGitHasNoUserNameForFailsAfterTheChangeIsWritten() throws IOException {
        git(repository, "config", "user.name", "");

        assertCommitFailed("name");
    }

    @Test
    void aTextResultOfAFailedCommitHasTheWarningAndExitStatus3() throws IOException {
        addPreCommitHook("exit 1");

        Result result = rename(repository);

        assertEquals(3, result.exitCode(), result.out());
        assertTrue(result.out().contains("Warning (commit-failed): The change is applied"), result.out());
    }

    @Test
    void whatAHookChangesWithoutStagingItStaysOutOfTheCommit() throws IOException {
        addPreCommitHook("echo hooked >> notes.txt");

        assertEquals(0, rename(repository).exitCode());

        assertEquals("Order.java", committedFiles(repository));
        assertEquals(" M notes.txt\n", status(repository));
    }

    @Test
    void aHookThatPrintsALotAndLeavesAProcessRunningDoesNotBlockTheCommit() throws IOException {
        // The process in the background keeps the hook's output open.
        addPreCommitHook("head -c 3000000 /dev/zero | tr '\\0' x\n(cd / && sleep 20) &");

        long start = System.nanoTime();
        Result result = rename(repository);

        assertEquals(0, result.exitCode(), result.out());
        assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(15));
    }

    @Test
    void aRefusedRefactoringCommitsNothing() throws IOException {
        Result result =
                run(repository, "rename", "--file", "Order.java", "--at", "1:1", "--new-name", "sum", "--commit");

        assertEquals(1, result.exitCode(), result.out());
        assertEquals("first", lastSubject(repository));
    }

    @Test
    void inAMavenProjectAChangedBuildFileOrResourceStopsItAndADocumentDoesNot() throws IOException {
        Files.delete(repository.resolve("Order.java"));
        write(repository, "pom.xml", """
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>example</groupId>
                  <artifactId>order</artifactId>
                  <version>1</version>
                  <properties>
                    <maven.compiler.release>25</maven.compiler.release>
                    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                  </properties>
                </project>
                """);
        String file = "src/main/java/Order.java";
        write(repository, file, ORDER);
        commitAll(repository, "maven");
        write(repository, "src/main/resources/data.bin", "x\n");

        Result refused = rename(repository, file);
        Files.delete(repository.resolve("src/main/resources/data.bin"));
        write(repository, "README.md", "new\n");
        Result committed = rename(repository, file);

        assertTrue(refused.out().contains("Refused (uncommitted-changes)"), refused.out());
        assertTrue(refused.out().contains("src/main/resources/data.bin"), refused.out());
        assertEquals(0, committed.exitCode(), committed.out());
        assertEquals(file, committedFiles(repository));
    }

    private record Result(int exitCode, String out) {}

    private Result rename(Path workspace) throws IOException {
        return rename(workspace, "Order.java");
    }

    private Result rename(Path workspace, String file) throws IOException {
        return run(
                workspace,
                "rename",
                "--file",
                file,
                "--selection-pattern",
                "int (count)",
                "--new-name",
                "sum",
                "--commit");
    }

    private static Result run(Path workspace, String command, String... options) {
        List<String> args = new ArrayList<>(List.of(command, "--experimental", "--workspace", workspace.toString()));
        args.addAll(List.of(options));
        var out = new ByteArrayOutputStream();
        var printed = new PrintStream(out, true, StandardCharsets.UTF_8);
        int exitCode = Main.run(args.toArray(String[]::new), printed, printed);
        return new Result(exitCode, out.toString(StandardCharsets.UTF_8));
    }

    /** The exit code is 1, nothing is written and nothing is committed. */
    private void assertRefused(String code, String messagePart) throws IOException {
        String head = git(repository, "rev-parse", "HEAD");
        String before = read(repository, "Order.java");

        Result result = rename(repository);

        assertEquals(1, result.exitCode(), result.out());
        assertTrue(result.out().contains("Refused (" + code + ")"), result.out());
        assertTrue(result.out().contains(messagePart), result.out());
        assertEquals(before, read(repository, "Order.java"));
        assertEquals(head, git(repository, "rev-parse", "HEAD"));
    }

    private void assertCommitFailed(String gitSays) throws IOException {
        String head = git(repository, "rev-parse", "HEAD");

        Result result = run(
                repository,
                "rename",
                "--file",
                "Order.java",
                "--selection-pattern",
                "int (count)",
                "--new-name",
                "sum",
                "--commit",
                "--json");

        assertEquals(3, result.exitCode(), result.out());
        assertTrue(result.out().contains("\"status\": \"success\""), result.out());
        assertTrue(result.out().contains("\"code\": \"commit-failed\""), result.out());
        assertTrue(result.out().contains(gitSays), result.out());
        assertTrue(result.out().contains(SUBJECT), result.out());
        assertEquals(RENAMED, read(repository, "Order.java"));
        assertEquals(head, git(repository, "rev-parse", "HEAD"));
        assertEquals("M  Order.java\n", status(repository));
    }

    /** Leaves {@code main} in the middle of the operation, with its conflict resolved and staged. */
    private void startAndResolve(String operation) throws IOException {
        git(repository, "checkout", "-q", "-b", "side");
        write(repository, "notes.txt", "side\n");
        commitAll(repository, "side");
        git(repository, "checkout", "-q", "main");
        write(repository, "notes.txt", "main\n");
        commitAll(repository, "main");
        gitThatFails(repository, operation, "side");
        write(repository, "notes.txt", "resolved\n");
        git(repository, "add", "notes.txt");
    }

    private void addSubmodule(String directory) throws IOException {
        Path library = temporary.resolve("library");
        initialize(library);
        write(library, "Order.java", ORDER);
        commitAll(library, "library");
        git(
                repository,
                "-c",
                "protocol.file.allow=always",
                "-c",
                "core.autocrlf=false",
                "submodule",
                "add",
                "-q",
                library.toString(),
                directory);
        configure(repository.resolve(directory));
        commitAll(repository, "submodule");
    }

    private void addPreCommitHook(String script) throws IOException {
        write(repository, ".git/hooks/pre-commit", "#!/bin/sh\n" + script + "\n");
        assertTrue(repository.resolve(".git/hooks/pre-commit").toFile().setExecutable(true));
    }

    private void initialize(Path directory) throws IOException {
        Files.createDirectories(directory);
        git(directory, "init", "-q", "-b", "main");
        configure(directory);
    }

    private void configure(Path directory) throws IOException {
        for (String setting : List.of(
                "user.name=Test",
                "user.email=test@example.com",
                "commit.gpgsign=false",
                "core.autocrlf=false",
                "core.editor=true",
                // Each can leave a process behind that holds files of the temporary directory.
                "core.fsmonitor=false",
                "gc.auto=0",
                "maintenance.auto=false")) {
            String[] nameAndValue = setting.split("=", 2);
            git(directory, "config", nameAndValue[0], nameAndValue[1]);
        }
    }

    private void commitAll(Path directory, String message) throws IOException {
        git(directory, "add", "--all");
        git(directory, "commit", "-q", "-m", message);
    }

    private String lastSubject(Path directory) throws IOException {
        return git(directory, "log", "-1", "--format=%s").strip();
    }

    private String committedFiles(Path directory) throws IOException {
        return git(directory, "-c", "core.quotePath=false", "show", "--name-only", "--format=", "HEAD")
                .strip();
    }

    private String status(Path directory) throws IOException {
        return git(directory, "status", "--porcelain", "--untracked-files=all");
    }

    private String git(Path directory, String... arguments) throws IOException {
        return runGit(directory, 0, arguments);
    }

    private void gitThatFails(Path directory, String... arguments) throws IOException {
        runGit(directory, 1, arguments);
    }

    private String runGit(Path directory, int expectedExitCode, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        Path output = Files.createTempFile(temporary, "git", ".out");
        Path errors = Files.createTempFile(temporary, "git", ".err");
        var builder = new ProcessBuilder(command)
                .directory(directory.toFile())
                .redirectOutput(output.toFile())
                .redirectError(errors.toFile());
        builder.environment().put("GIT_EDITOR", "true");
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process = builder.start();
        process.getOutputStream().close();
        try {
            if (!process.waitFor(1, TimeUnit.MINUTES)) {
                throw new IOException("git did not end: " + command);
            }
        } catch (InterruptedException e) {
            throw new IOException(e);
        } finally {
            process.destroyForcibly();
        }
        assertEquals(expectedExitCode, process.exitValue(), () -> command + " " + readString(errors));
        return Files.readString(output);
    }

    private static String readString(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    private static void write(Path directory, String file, String text) throws IOException {
        Path path = directory.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }

    private static String read(Path directory, String file) throws IOException {
        return Files.readString(directory.resolve(file));
    }
}
