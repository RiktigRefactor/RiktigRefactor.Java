package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which files a workspace holds. */
class WorkspaceTests {
    @TempDir
    Path directory;

    private Path write(String file, String text) throws IOException {
        Path path = directory.resolve(file);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, text);
    }

    private void assertSources(String... files) throws IOException, InputException {
        assertEquals(Set.of(files), Workspace.load(directory).sources().keySet());
    }

    @Test
    void packagesMayBeNamedLikeOutputDirectories() throws IOException, InputException {
        for (String name : List.of("build", "out", "target", "node_modules")) {
            write("app/" + name + "/Step.java", "package app." + name + "; class Step {}");
        }

        assertSources("app/build/Step.java", "app/out/Step.java", "app/target/Step.java", "app/node_modules/Step.java");
    }

    @Test
    void aDirectoryBelowSrcIsNotOutputWhateverItsFilesDeclare() throws IOException, InputException {
        write("src/build/Step.java", "package app; class Step {}");

        assertSources("src/build/Step.java");
    }

    @Test
    void theOutputOfAModuleBelowSrcIsNotRead() throws IOException, InputException {
        write("src/shop/pom.xml", "<project/>");
        write("src/shop/src/main/java/Shop.java", "class Shop {}");
        write("src/shop/target/generated-sources/Step.java", "class Step {}");

        assertSources("src/shop/src/main/java/Shop.java");
    }

    @Test
    void aModuleMayBeNamedLikeAnOutputDirectory() throws IOException, InputException {
        write("build/pom.xml", "<project/>");
        write("build/src/main/java/app/Step.java", "package app; class Step {}");

        assertSources("build/src/main/java/app/Step.java");
    }

    @Test
    void outputDirectoriesAreNotRead() throws IOException, InputException {
        write("Main.java", "class Main {}");
        write("build/generated/app/build/Step.java", "package app.build; class Step {}");
        write("target/generated-sources/app/Step.java", "package app; class Step {}");
        write("out/Step.java", "class Step {}");
        write("web/node_modules/library/Step.java", "package app; class Step {}");
        write(".cache/app/Step.java", "package app; class Step {}");

        assertSources("Main.java");
    }

    @Test
    void aLinkedDirectoryWithSourcesOutsideTheWorkspaceIsRefused() throws IOException {
        write("shared/Shared.java", "class Shared {}");
        write("app/Main.java", "class Main {}");
        Files.createSymbolicLink(directory.resolve("app/shared"), directory.resolve("shared"));

        InputException error = assertThrows(InputException.class, () -> Workspace.load(directory.resolve("app")));

        assertTrue(error.getMessage().contains("shared/Shared.java"), error.getMessage());
    }

    @Test
    void aLinkedDirectoryWhoseSourcesAreReadAnywayIsAccepted() throws IOException, InputException {
        write("shared/Shared.java", "class Shared {}");
        Files.createSymbolicLink(directory.resolve("link"), directory.resolve("shared"));
        Files.createSymbolicLink(directory.resolve("shared/around"), directory);

        assertSources("shared/Shared.java");
    }

    @Test
    void aLinkedDirectoryWithoutSourcesIsAccepted() throws IOException, InputException {
        write("app/Main.java", "class Main {}");
        write("data/readme.txt", "no sources");
        Files.createSymbolicLink(directory.resolve("app/data"), directory.resolve("data"));

        assertEquals(
                Set.of("Main.java"),
                Workspace.load(directory.resolve("app")).sources().keySet());
    }

    @Test
    void aFileThatIsNotUtf8IsNamed() throws IOException {
        Path file = write("app/Main.java", "");
        Files.write(file, "class Main { String s = \"é\"; }".getBytes(StandardCharsets.ISO_8859_1));

        InputException error = assertThrows(InputException.class, () -> Workspace.load(directory));

        assertTrue(error.getMessage().contains("app/Main.java is not UTF-8"), error.getMessage());
    }
}
