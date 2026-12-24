package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExplanationsTests {
    private static List<String> constantsOf(Class<?> codes) throws IllegalAccessException {
        List<String> values = new ArrayList<>();
        for (Field field : codes.getFields()) {
            values.add((String) field.get(null));
        }
        assertFalse(values.isEmpty());
        return values;
    }

    @Test
    void everyCodeThatTheToolCanReturnHasAnExplanation() throws IllegalAccessException {
        List<String> codes = constantsOf(RefusalCodes.class);
        codes.addAll(constantsOf(WarningCodes.class));
        codes.add("name-in-string");

        for (String code : codes) {
            var explanation = Explanations.of(code);
            assertNotNull(explanation, code + " has no row in refusal-codes.md");
            assertFalse(((List<?>) explanation.get("nextSteps")).isEmpty(), code);
        }
    }

    @Test
    void aCodeThatIsARefusalAndAWarningExplainsBoth() {
        var meaning = (String) Explanations.of("dynamic-access").get("meaning");

        assertEquals(true, meaning.contains(" As a warning: "), meaning);
    }
}
