package io.github.riktigrefactor.java.extractmethod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Warning;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AnnotationWarningsTests {
    @Test
    void anAnnotationThatStaysOnItsMethodGivesNoWarning() {
        assertEquals(List.of(), warningsFor("@Traced static int twice(int value)"));
    }

    @Test
    void anAnnotationThatTheNewSignatureRepeatsGivesAWarning() {
        assertEquals(List.of("framework-may-use"), warningsFor("static int twice(@Checked int value)"));
    }

    private static List<String> warningsFor(String method) {
        String source = """
                import java.lang.annotation.ElementType;
                import java.lang.annotation.Target;

                class Shop {
                    @interface Traced {}

                    @Target(ElementType.TYPE_USE)
                    @interface Checked {}

                    %s {
                        return value * 2;
                    }
                }
                """.formatted(method);
        int start = source.indexOf("value * 2");
        Outcome outcome = ExtractMethod.run(
                Map.of("Shop.java", source), "Shop.java", start, start + "value * 2".length(), "doubled");
        return assertInstanceOf(Outcome.Success.class, outcome).warnings().stream()
                .map(Warning::code)
                .toList();
    }
}
