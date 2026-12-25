package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A workspace without a build file of its own, with builds in directories below it. No build runs. */
class BuildsBelowTests {
    @TempDir
    Path directory;

    @Test
    void theDirectoryOfTheOneBuildBelowIsNamed() throws IOException {
        javaProject("app", "pom.xml");

        assertNamed("app");
    }

    @Test
    void severalBuildsAreNamedSortedAndCutOffAfterFive() throws IOException {
        javaProject("g", "pom.xml");
        javaProject("f", "build.gradle");
        javaProject("e", "build.gradle.kts");
        javaProject("d", "settings.gradle");
        javaProject("c", "settings.gradle.kts");
        javaProject("b", "pom.xml");
        javaProject("a", "pom.xml");

        assertNamed("a, b, c, d, e and 2 more");
    }

    @Test
    void onlyTheTopmostBuildsAreNamed() throws IOException {
        javaProject("lib/core", "pom.xml");
        write("lib/pom.xml");
        javaProject("tools/cli", "build.gradle");

        assertNamed("lib, tools/cli");
    }

    @Test
    void aBuildThatHoldsNoJavaFileThatIsReadDoesNotCount() throws IOException, InputException, BuildProblem {
        write("Main.java");
        write("docs/pom.xml");
        javaProject("web/node_modules/library", "build.gradle");
        javaProject("target/it/sample", "pom.xml");
        javaProject(".cache/sample", "pom.xml");

        assertNull(open(directory));
    }

    @Test
    void aPlainDirectoryIsAccepted() throws IOException, InputException, BuildProblem {
        write("src/shop/Order.java");

        assertNull(open(directory));
    }

    @Test
    void aDirectoryInsideAProjectIsCompiledAsBefore() throws IOException, InputException, BuildProblem {
        write("pom.xml");
        javaProject("modules/app", "pom.xml");

        assertNull(open(directory.resolve("modules")));
    }

    private void javaProject(String at, String buildFile) throws IOException {
        write(at + "/" + buildFile);
        write(at + "/src/main/java/App.java");
    }

    private void write(String file) throws IOException {
        Path path = directory.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "");
    }

    private static BuiltWorkspace open(Path path) throws IOException, InputException, BuildProblem {
        Workspace workspace = Workspace.load(path);
        return BuiltWorkspace.open(path, workspace.root(), workspace.sources(), line -> {});
    }

    private void assertNamed(String directories) {
        InputException error = assertThrows(InputException.class, () -> open(directory));

        assertEquals(
                "There is no Maven or Gradle build in " + directory
                        + " itself, only in directories below it. Use one of these as the workspace: " + directories
                        + ".",
                error.getMessage());
    }
}
