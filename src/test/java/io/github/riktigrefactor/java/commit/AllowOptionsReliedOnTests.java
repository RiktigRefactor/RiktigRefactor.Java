package io.github.riktigrefactor.java.commit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.analysis.TextEdit;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/** No refactoring takes two {@code allow…} options that it can need, so these stand in for one. */
class AllowOptionsReliedOnTests {
    private static final Outcome.Success SUCCESS = successThatWrites("new");
    private static final Map<String, Object> BOTH = Map.of("allowFirst", true, "allowSecond", true, "newName", "n");

    @Test
    void ofTwoOptionsOnlyTheNeededOneIsReliedOn() throws IOException {
        assertEquals(List.of("allowSecond"), reliedOn(BOTH, options -> options.contains("allowSecond")));
    }

    @Test
    void bothOptionsAreReliedOnWhenBothAreNeeded() throws IOException {
        assertEquals(
                List.of("allowFirst", "allowSecond"),
                reliedOn(BOTH, options -> options.containsAll(Set.of("allowFirst", "allowSecond"))));
    }

    @Test
    void neitherOptionIsReliedOnWhenNeitherIsNeeded() throws IOException {
        assertEquals(List.of(), reliedOn(BOTH, options -> true));
    }

    @Test
    void ofTwoOptionsThatCoverForEachOtherOneIsReliedOn() throws IOException {
        assertEquals(
                List.of("allowSecond"),
                reliedOn(BOTH, options -> options.contains("allowFirst") || options.contains("allowSecond")));
    }

    @Test
    void anOptionWithoutWhichTheEditsAreOthersIsReliedOn() throws IOException {
        assertEquals(
                List.of("allowFirst"),
                CommitMessages.allowOptionsReliedOn(
                        Map.of("allowFirst", true), SUCCESS, options -> successThatWrites("other")));
    }

    @Test
    void nothingIsRunAgainWithoutAnAllowOptionThatIsOn() throws IOException {
        assertEquals(
                List.of(),
                CommitMessages.allowOptionsReliedOn(
                        Map.of("allowFirst", false, "newName", "n"), SUCCESS, options -> fail("ran again")));
    }

    /** With a refactoring that succeeds only with the options that {@code succeedsWith} accepts. */
    private static List<String> reliedOn(Map<String, Object> options, Predicate<Set<String>> succeedsWith)
            throws IOException {
        return CommitMessages.allowOptionsReliedOn(
                new LinkedHashMap<>(options),
                SUCCESS,
                given -> succeedsWith.test(given.keySet())
                        ? SUCCESS
                        : Outcome.refuse("dynamic-access", "no", "A.java", 0, 0));
    }

    private static Outcome.Success successThatWrites(String text) {
        return new Outcome.Success(List.of(new TextEdit("A.java", 0, 1, text)), List.of());
    }
}
