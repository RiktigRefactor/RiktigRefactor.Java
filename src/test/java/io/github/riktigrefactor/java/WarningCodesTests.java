package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The commit message depends on what a warning says, so each code has to be classified. */
class WarningCodesTests {
    private static final Pattern NEW_WARNING = Pattern.compile("new Warning\\(\\s*(\\S+)");

    @Test
    void everyCodeIsClassifiedOnce() throws IllegalAccessException {
        for (Field field : WarningCodes.class.getFields()) {
            String code = (String) field.get(null);
            assertTrue(
                    WarningCodes.SOMETHING_MAY_BREAK.contains(code) != WarningCodes.NOTHING_BREAKS.contains(code),
                    code + " has to be in one of the two sets of WarningCodes");
        }
    }

    @Test
    void everyWarningHasACodeOfThatClass() throws IOException {
        List<Path> sources;
        try (var files = Files.walk(Path.of("src", "main", "java"))) {
            sources = files.filter(file -> file.toString().endsWith(".java")).toList();
        }
        int warnings = 0;
        for (Path source : sources) {
            Matcher warning = NEW_WARNING.matcher(Files.readString(source));
            while (warning.find()) {
                warnings++;
                assertTrue(warning.group(1).startsWith("WarningCodes."), source + ": " + warning.group());
            }
        }
        assertFalse(warnings == 0);
    }

    @Test
    void aCodeThatNobodyClassifiedCountsAsABreak() {
        assertEquals(true, WarningCodes.saysThatSomethingMayBreak("a-new-code"));
    }
}
