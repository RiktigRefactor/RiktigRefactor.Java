package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refactorings;
import io.github.riktigrefactor.java.Request;
import io.github.riktigrefactor.java.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A workspace without a build file of its own, inside a directory that has one. No build runs. */
class EnclosingProjectTests {
    @TempDir
    Path directory;

    @Test
    void aSourceDirectoryOfAProjectIsRefused() throws IOException {
        write("shop/pom.xml", "<project/>");
        write("shop/src/main/java/app/App.java");
        write("shop/src/test/java/app/AppTest.java");

        assertNamed("shop", "shop/src/main/java");
        assertNamed("shop", "shop/src/main/java/app");
        assertNamed("shop", "shop/src/test/java");
        assertNamed("shop", "shop/src/main");
        assertNamed("shop", "shop/src");
    }

    @Test
    void aDeclaredSourceDirectoryIsRefused() throws IOException {
        write("shop/pom.xml", """
                <project><build>
                  <sourceDirectory>${project.basedir}/code</sourceDirectory>
                </build></project>
                """);
        write("shop/code/App.java");
        write("tool/build.gradle", "sourceSets { main { java { srcDirs = ['sources'] } } }");
        write("tool/sources/app/App.java");

        assertNamed("shop", "shop/code");
        assertNamed("tool", "tool/sources/app");
    }

    @Test
    void aGradleSubprojectWithoutABuildFileIsRefused() throws IOException {
        write("shop/settings.gradle", "include 'lib'");
        write("shop/lib/src/main/java/App.java");

        assertNamed("shop", "shop/lib");
        assertNamed("shop", "shop/lib/src/main/java");
    }

    @Test
    void theOutermostBuildThatHasTheModuleIsNamed() throws IOException {
        write("shop/pom.xml", "<project><modules><module>parts</module></modules></project>");
        write("shop/parts/pom.xml", "<project><modules><module>app</module></modules></project>");
        write("shop/parts/app/pom.xml", "<project/>");
        write("shop/parts/app/src/main/java/App.java");

        assertNamed("shop", "shop/parts/app/src/main/java");
    }

    @Test
    void aBuildFileThatHasNothingToDoWithTheDirectoryIsNoObstacle() throws IOException, InputException, BuildProblem {
        write("home/pom.xml", "<project/>");
        write("home/experiments/App.java");
        write("home/other/src/main/java/App.java");
        write("home/src/test/resources/sample/App.java");

        assertNull(open("home/experiments"));
        assertNull(open("home/other/src/main/java"));
        assertNull(open("home/src/test/resources/sample"));
    }

    @Test
    void aBuildFileOutsideTheGitRepositoryIsNoObstacle() throws IOException, InputException, BuildProblem {
        write("home/pom.xml", "<project/>");
        write("home/src/main/java/.git/HEAD");
        write("home/src/main/java/App.java");

        assertNull(open("home/src/main/java"));
    }

    @Test
    void buildsBelowAreNamedAlsoUnderAStrayBuildFile() throws IOException {
        write("home/pom.xml", "<project/>");
        write("home/work/app/pom.xml", "<project/>");
        write("home/work/app/src/main/java/App.java");

        InputException error = assertThrows(InputException.class, () -> open("home/work"));

        assertEquals(
                "There is no Maven or Gradle build in " + directory.resolve("home/work")
                        + " itself, only in directories below it. Use one of these as the workspace: app.",
                error.getMessage());
    }

    @Test
    void codeThatDoesNotCompileNamesTheDirectoryAroundItThatHasABuildFile() throws IOException, InputException {
        write("shop/pom.xml", "<project/>");
        write("shop/scripts/App.java", "import org.lib.Thing; class App { int total; }");

        Refactorings.Result result = Refactorings.run(new Request(
                "rename",
                directory.resolve("shop/scripts").toString(),
                new Request.Location("App.java", null, null, "int (total)"),
                Map.of("newName", "sum", "experimental", true)));

        assertEquals(
                "If the code is part of the project in "
                        + directory.toRealPath().resolve("shop") + ", use that directory as the workspace.",
                ((Outcome.Refused) result.outcome()).reason().suggestion());
    }

    @Test
    void aModuleThatAPomElsewhereInTheRepositoryListsIsRefused() throws IOException {
        write("repository/.git/HEAD");
        write("repository/parent/pom.xml", "<project><modules><module>../app</module></modules></project>");
        write("repository/app/pom.xml", "<project/>");
        write("repository/app/src/main/java/App.java");

        assertListedElsewhere("repository/parent", "repository/app");
    }

    @Test
    void aProjectThatGradleSettingsBesideItIncludeFlatIsRefused() throws IOException {
        write("root/settings.gradle", "includeFlat 'lib', 'app'");
        write("app/build.gradle");
        write("app/src/main/java/App.java");

        assertListedElsewhere("root", "app");
    }

    private void assertListedElsewhere(String listing, String workspace) throws IOException {
        BuildProblem problem = assertThrows(BuildProblem.class, () -> open(workspace));
        Path real = directory.toRealPath();

        assertEquals(
                "The build in " + real.resolve(listing)
                        + " has the workspace as a module, though it is not in a directory around it. The tool does not"
                        + " support that, because it would miss the uses in the other modules.",
                problem.getMessage());
    }

    private void write(String file) throws IOException {
        write(file, "");
    }

    private void write(String file, String text) throws IOException {
        Path path = directory.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }

    private BuiltWorkspace open(String at) throws IOException, InputException, BuildProblem {
        Path path = directory.resolve(at);
        Workspace workspace = Workspace.load(path);
        return BuiltWorkspace.open(path, workspace.root(), workspace.sources(), line -> {});
    }

    private void assertNamed(String project, String workspace) throws IOException {
        InputException error = assertThrows(InputException.class, () -> open(workspace));
        Path named = directory.toRealPath().resolve(project);

        assertEquals(
                "The workspace is source code of the project in " + named
                        + ", and only that project's build tells how it is compiled and what else uses it. Use " + named
                        + " as the workspace.",
                error.getMessage());
    }
}
