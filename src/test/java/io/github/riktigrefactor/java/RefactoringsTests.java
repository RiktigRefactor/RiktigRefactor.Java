package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The library entry point, which every interface uses. */
class RefactoringsTests {
    private static final String PROGRAM = """
            class Program {
                static int twice(int count) {
                    return count * 2;
                }
            }
            """;

    @TempDir
    Path workspace;

    private Request rename(Request.Location location, Map<String, Object> options) throws IOException {
        Files.writeString(workspace.resolve("Program.java"), PROGRAM);
        return new Request("rename", workspace.toString(), location, options);
    }

    private static Request.Location at(Integer line, Integer column, String pattern) {
        Request.Position position = line == null ? null : new Request.Position(line, column);
        return new Request.Location("Program.java", position, null, pattern);
    }

    private static String refusalCode(Refactorings.Result result) {
        return ((Outcome.Refused) result.outcome()).reason().code();
    }

    private String codeFor(Request.Location location) throws IOException, InputException {
        return refusalCode(Refactorings.run(rename(location, Map.of("newName", "n", "experimental", true))));
    }

    @Test
    void aRequestWithoutExperimentalIsRefused() throws IOException, InputException {
        var result = Refactorings.run(rename(at(2, 26, null), Map.of("newName", "n")));

        assertEquals("experimental-refactoring", refusalCode(result));
    }

    @Test
    void anOptionThatTheRefactoringDoesNotTakeIsAnError() throws IOException {
        Request request = rename(at(2, 26, null), Map.of("newName", "n", "experimental", true, "newNmae", "n"));

        assertThrows(InputException.class, () -> Refactorings.run(request));
    }

    @Test
    void aPatternAloneGivesTheLocation() throws IOException, InputException {
        Request request = rename(at(null, null, "int (count)\\)"), Map.of("newName", "n", "experimental", true));

        Refactorings.run(request).apply();

        assertEquals(PROGRAM.replace("count", "n"), Files.readString(workspace.resolve("Program.java")));
    }

    @Test
    void aPatternThatDoesNotMatchThePositionIsRefused() throws IOException, InputException {
        assertEquals("selection-pattern-mismatch", codeFor(at(2, 26, "twice")));
    }

    @Test
    void aPatternForPartOfTheTokenAtThePositionIsRefused() throws IOException, InputException {
        assertEquals("selection-pattern-mismatch", codeFor(at(2, 26, "coun")));
    }

    @Test
    void aPatternWithSurroundingCodeChecksTheGroup() throws IOException, InputException {
        Request request = rename(at(2, 26, "int (count)"), Map.of("newName", "n", "experimental", true));

        assertEquals(Outcome.Success.class, Refactorings.run(request).outcome().getClass());
    }

    @Test
    void aPatternThatMatchesTwiceIsRefused() throws IOException, InputException {
        assertEquals("pattern-ambiguous", codeFor(at(null, null, "(count)")));
    }

    @Test
    void aPatternThatMatchesNowhereIsRefused() throws IOException, InputException {
        assertEquals("pattern-not-found", codeFor(at(null, null, "(total)")));
    }

    @Test
    void aPatternWithoutAGroupCannotGiveTheLocation() throws IOException, InputException {
        assertEquals("invalid-selection-pattern", codeFor(at(null, null, "count")));
    }

    @Test
    void aFileOutsideTheWorkspaceIsAnError() throws IOException {
        Request request = rename(
                new Request.Location("../Program.java", new Request.Position(1, 1), null, null),
                Map.of("newName", "n", "experimental", true));

        assertThrows(InputException.class, () -> Refactorings.run(request));
    }
}
