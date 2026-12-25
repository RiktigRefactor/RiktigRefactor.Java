package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Package-private code is visible outside the workspace when its package has files there. */
class PackageOutsideWorkspaceTests {
    private static final String PROGRAM = """
            package shop;

            class Program {
                static int twice(int count) {
                    return count * 2;
                }

                private static int thrice(int count) {
                    return count * 3;
                }
            }
            """;

    @TempDir
    Path project;

    private void write(String file, String text) throws IOException {
        Path path = project.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }

    private List<String> warningsOfRenaming(String name) throws IOException, InputException {
        write("src/main/java/shop/Program.java", PROGRAM);
        var request = new Request(
                "rename",
                project.resolve("src/main/java").toString(),
                new Request.Location("shop/Program.java", null, null, "int (" + name + ")\\("),
                Map.of("newName", "n", "experimental", true));
        var success = (Outcome.Success) Refactorings.run(request).outcome();
        return success.warnings().stream().map(Warning::code).toList();
    }

    @Test
    void aTestOfThePackageBesideTheWorkspaceCouldUseIt() throws IOException, InputException {
        write("src/test/java/shop/ProgramTest.java", "package shop;\n\nclass ProgramTest {}\n");

        assertEquals(List.of(WarningCodes.VISIBLE_OUTSIDE_WORKSPACE), warningsOfRenaming("twice"));
    }

    @Test
    void anywhereInTheGitRepositoryCounts() throws IOException, InputException {
        Files.createDirectories(project.resolve(".git"));
        write("tools/Check.java", "package shop;\n\nclass Check {}\n");

        assertEquals(List.of(WarningCodes.VISIBLE_OUTSIDE_WORKSPACE), warningsOfRenaming("twice"));
    }

    @Test
    void filesOfOtherPackagesCannotUseIt() throws IOException, InputException {
        Files.createDirectories(project.resolve(".git"));
        write("src/test/java/till/TillTest.java", "package till;\n\nclass TillTest {}\n");

        assertEquals(List.of(), warningsOfRenaming("twice"));
    }

    @Test
    void aPrivateMethodStaysHidden() throws IOException, InputException {
        write("src/test/java/shop/ProgramTest.java", "package shop;\n\nclass ProgramTest {}\n");

        assertEquals(List.of(), warningsOfRenaming("thrice"));
    }
}
