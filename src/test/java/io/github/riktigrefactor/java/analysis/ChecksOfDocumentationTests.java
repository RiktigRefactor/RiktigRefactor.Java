package io.github.riktigrefactor.java.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.makestatic.MakeMethodStatic;
import io.github.riktigrefactor.java.rename.Rename;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A build can have the compiler check documentation comments. */
class ChecksOfDocumentationTests {
    private static final String SOURCE = """
            /** A shop. */
            class Shop {
                /** The price of nothing. */
                int base;

                /**
                 * Adds.
                 *
                 * @param quantity how many
                 * @return the sum
                 */
                int total(int quantity) {
                    return base + quantity;
                }

                /** As {@link #total(int)}. */
                void other() {}

                /** Makes one. */
                Shop() {}
            }
            """;

    private static Program checkedWith(String... options) {
        return Program.of(Map.of("Shop.java", SOURCE), new CompilerSettings(List.of(options), null));
    }

    private static int total() {
        return SOURCE.indexOf("total(");
    }

    @Test
    void aRenameThatUpdatesTheLinksIsAccepted() {
        assertInstanceOf(
                Outcome.Success.class,
                Rename.run(checkedWith("-Xdoclint:reference", "-Werror"), "Shop.java", total(), "sum"));
    }

    @Test
    void aCommentWithAnUpdatedLinkIsNotLost() {
        Outcome outcome = Rename.run(checkedWith(), "Shop.java", total(), "sum");

        assertEquals(List.of(), assertInstanceOf(Outcome.Success.class, outcome).warnings());
    }

    @Test
    void aRefusalNamesTheLinkOnWhichTheBuildWouldFail() {
        assertEquals(
                "The result would not compile: reference not found, in the documentation at" + " '#total(int)}. */'",
                messageOfMakeStatic("-Xdoclint:reference"));
    }

    @Test
    void aRefusalNamesTheWarningOnWhichTheBuildWouldFail() {
        assertEquals(
                "The result would not compile: no @param for shop (a warning, on which the build fails), in the"
                        + " documentation at 'static int total(Shop shop, int quantity) {'",
                messageOfMakeStatic("-Xdoclint:missing/package", "-Werror"));
    }

    private static String messageOfMakeStatic(String... options) {
        Outcome outcome = MakeMethodStatic.run(checkedWith(options), "Shop.java", total(), null);
        return assertInstanceOf(Outcome.Refused.class, outcome).reason().message();
    }
}
