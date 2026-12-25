package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** The specification's "Writing files": apply writes every file, or none. */
class WritingFilesTests {
    private static final String PROGRAM = """
            class Program {
                static int twice(int count) {
                    return count * 2;
                }
            }
            """;
    private static final String CALLER = """
            class Caller {
                static int four() {
                    return Program.twice(2);
                }
            }
            """;

    @TempDir
    Path directory;

    private Path workspace;
    private Path outside;

    @BeforeEach
    void createDirectories() throws IOException {
        workspace = Files.createDirectory(directory.resolve("workspace"));
        outside = Files.createDirectory(directory.resolve("outside"));
        Files.writeString(workspace.resolve("Program.java"), PROGRAM);
    }

    /** Renames {@code twice}, which changes Program.java and the file of its caller. */
    private static Refactorings.Result renameTwice(Path workspace) throws IOException, InputException {
        Refactorings.Result result = Refactorings.run(new Request(
                "rename",
                workspace.toString(),
                new Request.Location("Program.java", null, null, "int (twice)"),
                Map.of("newName", "doubled", "experimental", true)));
        assertEquals(Outcome.Success.class, result.outcome().getClass());
        return result;
    }

    private void assertWritesNothing(Refactorings.Result result, String namedFile) throws IOException {
        InputException error = assertThrows(InputException.class, result::apply);

        assertTrue(error.getMessage().contains(namedFile), error.getMessage());
        assertEquals(PROGRAM, Files.readString(workspace.resolve("Program.java")));
    }

    @Test
    void aFileWithSeveralNamesIsNotEdited() throws IOException, InputException {
        Files.createLink(outside.resolve("Other.java"), workspace.resolve("Program.java"));

        Outcome outcome = Refactorings.run(new Request(
                        "rename",
                        workspace.toString(),
                        new Request.Location("Program.java", null, null, "int (twice)"),
                        Map.of("newName", "doubled", "experimental", true)))
                .outcome();

        assertEquals("several-file-names", ((Outcome.Refused) outcome).reason().code());
    }

    @Test
    void aFileThatChangedSinceItWasReadStopsEveryWrite() throws IOException, InputException {
        Path caller = Files.writeString(workspace.resolve("Caller.java"), CALLER);
        Refactorings.Result result = renameTwice(workspace);

        Files.writeString(caller, CALLER + "// edited meanwhile\n");

        assertWritesNothing(result, "Caller.java");
        assertEquals(CALLER + "// edited meanwhile\n", Files.readString(caller));
    }

    @Test
    void aFileThatWasDeletedSinceItWasReadStopsEveryWrite() throws IOException, InputException {
        Path caller = Files.writeString(workspace.resolve("Caller.java"), CALLER);
        Refactorings.Result result = renameTwice(workspace);

        Files.delete(caller);

        assertWritesNothing(result, "Caller.java");
        assertTrue(Files.notExists(caller));
    }

    @Test
    void aFileThatCannotBeWrittenStopsEveryWrite() throws IOException, InputException {
        Path caller = Files.writeString(workspace.resolve("Caller.java"), CALLER);
        Refactorings.Result result = renameTwice(workspace);

        assertTrue(caller.toFile().setWritable(false));
        try {
            assumeFalse(Files.isWritable(caller), "This user can write every file");
            assertWritesNothing(result, "Caller.java");
        } finally {
            caller.toFile().setWritable(true);
        }
    }

    @Test
    void aLinkToAFileOutsideTheWorkspaceIsNotWrittenThrough() throws IOException, InputException {
        Path target = Files.writeString(outside.resolve("Caller.java"), CALLER);
        Files.createSymbolicLink(workspace.resolve("Caller.java"), target);
        Refactorings.Result result = renameTwice(workspace);

        assertWritesNothing(result, "Caller.java");
        assertEquals(CALLER, Files.readString(target));
    }

    /** A junction needs no privilege to create, and the walk of the workspace goes into it. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aJunctionOutOfTheWorkspaceIsNotWrittenThrough() throws IOException, InputException, InterruptedException {
        Path target = Files.writeString(outside.resolve("Caller.java"), CALLER);
        Path junction = workspace.resolve("linked");
        Process mklink = new ProcessBuilder("cmd", "/c", "mklink", "/J", junction.toString(), outside.toString())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        assertEquals(0, mklink.waitFor());
        try {
            assertWritesNothing(renameTwice(workspace), "Caller.java");
            assertEquals(CALLER, Files.readString(target));
        } finally {
            // Removes the junction alone, so that deleting the temporary directory does not follow it.
            Files.delete(junction);
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aLinkToAFileInsideTheWorkspaceIsWrittenThrough() throws IOException, InputException {
        // The target has no .java name, so that the workspace holds the class once.
        Path target = Files.writeString(workspace.resolve("caller.txt"), CALLER);
        Path link = Files.createSymbolicLink(workspace.resolve("Caller.java"), target);

        renameTwice(workspace).apply();

        assertTrue(Files.isSymbolicLink(link));
        assertEquals(CALLER.replace("twice", "doubled"), Files.readString(target));
    }

    @Test
    void aWorkspaceThatIsReachedThroughALinkIsWritten() throws IOException, InputException {
        Path link = Files.createSymbolicLink(directory.resolve("link"), workspace);

        renameTwice(link).apply();

        assertEquals(PROGRAM.replace("twice", "doubled"), Files.readString(workspace.resolve("Program.java")));
    }
}
