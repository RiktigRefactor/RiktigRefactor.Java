package io.github.riktigrefactor.java.changecomment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refusal;
import io.github.riktigrefactor.java.analysis.CompilerSettings;
import io.github.riktigrefactor.java.analysis.Program;
import io.github.riktigrefactor.java.analysis.TextEdit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the cases can't express: the compiler's options, messages and what is not reported. */
class ChangeCommentTests {
    private static final String FILE = "Shop.java";
    private static final String SOURCE = """
            /** A shop. */
            class Shop {
                /** What it costs. */
                int price;

                // one
                // two
                private Shop() {}
            }
            """;

    private static Outcome change(Map<String, String> program, String comment, String newText) {
        int start = program.get(FILE).indexOf(comment);
        return ChangeComment.run(program, FILE, start, start + comment.length(), newText);
    }

    private static Refusal refusalOf(Outcome outcome) {
        return assertInstanceOf(Outcome.Refused.class, outcome).reason();
    }

    private static String textAfter(Map<String, String> program, Outcome outcome) {
        List<TextEdit> edits = assertInstanceOf(Outcome.Success.class, outcome).edits();
        return TextEdit.apply(program, edits).get(FILE);
    }

    private static Program checkedWith(String... options) {
        return Program.of(Map.of(FILE, SOURCE), new CompilerSettings(List.of(options), null));
    }

    @Test
    void theLossOfTheCommentIsNotReported() {
        Outcome outcome = change(Map.of(FILE, SOURCE), "/** What it costs. */", null);

        assertEquals(List.of(), assertInstanceOf(Outcome.Success.class, outcome).warnings());
    }

    @Test
    void theRefusalShowsTheWholeCommentAndItsPlace() {
        Refusal refusal = refusalOf(change(Map.of(FILE, SOURCE), "// two", null));

        assertTrue(refusal.message().endsWith("is:\n// one\n    // two"), refusal.message());
        assertEquals("// one\n    // two", SOURCE.substring(refusal.start(), refusal.end()));
    }

    @Test
    void whitespaceAroundTheRangeIsIgnored() {
        Map<String, String> program = Map.of(FILE, SOURCE);

        assertEquals(
                SOURCE.replace("    // one\n    // two\n", ""),
                textAfter(program, change(program, "\n    // one\n    // two\n    ", null)));
    }

    @Test
    void aProblemThatFailsTheCompilationWithItsOptionsIsRefused() {
        assertEquals(
                "would-introduce-errors",
                refusalOf(change(checkedWith("-Xdoclint:reference"), "/** What it costs. */", "/** {@link Gone} */"))
                        .code());
        assertEquals(
                "would-introduce-errors",
                refusalOf(change(checkedWith("-Xdoclint:missing/package", "-Werror"), "/** What it costs. */", null))
                        .code());
    }

    @Test
    void removingAnOrdinaryCommentCanJoinTwoMarkdownComments() {
        Map<String, String> program = Map.of(FILE, """
                class Shop {
                    /// One
                    // apart
                    /// two.
                    int price;
                }
                """);

        assertEquals("""
                class Shop {
                    /// One
                    /// two.
                    int price;
                }
                """, textAfter(program, change(program, "// apart", null)));
    }

    @Test
    void aLineBreakOfAnOldMacIsOne() {
        Map<String, String> program = Map.of(FILE, "class Shop {\r    // old\r    int price;\r}\r");

        assertEquals(
                "class Shop {\r    // a\r    // b\r    int price;\r}\r",
                textAfter(program, change(program, "// old", "// a\r\n// b\n")));
    }

    @Test
    void aFileOfNothingButACommentBecomesEmpty() {
        Map<String, String> program = Map.of(FILE, "\n// nothing yet\n");

        assertEquals("", textAfter(program, change(program, "// nothing yet", null)));
    }

    @Test
    void theModuleDeclarationOfABuildOfSeveralPartsIsNotInTheProgram() {
        assertEquals(
                "unsupported-place",
                refusalOf(ChangeComment.run(Map.of(FILE, SOURCE), "module-info.java", 0, 5, null))
                        .code());
    }
}
