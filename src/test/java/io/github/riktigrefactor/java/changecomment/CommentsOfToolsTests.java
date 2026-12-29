package io.github.riktigrefactor.java.changecomment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Compares the comments that are recognized with the tables of docs/change-comment.md. */
class CommentsOfToolsTests {
    private static final Pattern ROW =
            Pattern.compile("(?m)^\\| `([^`]+)` \\| ([^|]+) \\| \\[[^]]+]\\(https://\\S+\\) \\|$");

    /** What reads each comment that a section of the page has in its table. */
    private static Map<String, String> tableOf(String heading) throws IOException {
        String page = Files.readString(Path.of("docs", "change-comment.md")).replace("\r\n", "\n");
        String section = page.split("\n## " + Pattern.quote(heading) + "\n")[1].split("\n## ")[0];
        Map<String, String> table = new LinkedHashMap<>();
        var row = ROW.matcher(section);
        while (row.find()) {
            table.put(row.group(1), row.group(2));
        }
        assertFalse(table.isEmpty());
        return table;
    }

    @Test
    void everyToolIsDocumentedWithACommentThatItReads() throws IOException {
        Map<String, String> table = tableOf("Comments that other tools read");

        table.forEach((comment, tool) -> assertEquals(tool, CommentsOfTools.toolThatReads(comment), comment));
        assertEquals(Set.copyOf(CommentsOfTools.names()), new HashSet<>(table.values()));
    }

    @Test
    void everyDocumentedCommentOfTheLanguageIsRecognized() throws IOException {
        for (String comment : tableOf("Comments that change the program").keySet()) {
            WholeComment whole = WholeComment.allIn(comment).getFirst();
            assertTrue(CommentsOfTheLanguage.isRead(whole) || CommentsOfTheLanguage.isDirective(comment), comment);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"// why // NOSONAR", "/** Adds. NOPMD */", "/* see\n * @formatter:off */"})
    void theyAreFoundAnywhere(String comment) {
        assertFalse(CommentsOfTools.toolThatReads(comment) == null);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "// TODO: sort them",
                "// the language of the user",
                "// a region of the map",
                "/** {@link Order} */",
                "//@Override",
                "// fall back to the default"
            })
    void anOrdinaryCommentIsNone(String comment) {
        assertNull(CommentsOfTools.toolThatReads(comment));
    }
}
