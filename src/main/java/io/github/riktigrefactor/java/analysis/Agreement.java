package io.github.riktigrefactor.java.analysis;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Whether code means the same in two compilations: of a whole program, and of some of its files alone, where the rest
 * of the program is seen as class files.
 */
public final class Agreement {
    private Agreement() {}

    public record Difference(String file, String description) {}

    /** The first name or overriding in the files that is not the same in both, or null. */
    public static Difference difference(Compilation whole, Compilation part, Set<String> files) {
        Bindings inWhole = Bindings.seenFrom(whole, files);
        Bindings inPart = Bindings.seenFrom(part, files);
        Map<String, Bindings.Binding> expected = inPart.record(true);
        Map<String, Bindings.Binding> actual = inWhole.record(true);
        for (var entry : expected.entrySet()) {
            Bindings.Binding alone = entry.getValue();
            Bindings.Binding together = actual.get(entry.getKey());
            if (together == null || !together.binding().equals(alone.binding())) {
                String name = part.sources.get(alone.file()).substring((int) alone.start(), (int) alone.end());
                return new Difference(
                        alone.file(),
                        "there '" + (name.length() > 80 ? name.substring(0, 80) + "..." : name) + "' is "
                                + alone.binding() + ", but when all code is compiled together it is "
                                + (together == null ? "nothing" : together.binding()));
            }
        }
        if (actual.size() != expected.size()) {
            actual.keySet().removeAll(expected.keySet());
            Bindings.Binding extra = actual.values().iterator().next();
            return new Difference(extra.file(), "a name there refers to nothing that the tool can tell");
        }
        Set<String> overridingAlone = Overriding.in(part, inPart, files);
        Set<String> overridingTogether = Overriding.in(whole, inWhole, files);
        if (!overridingAlone.equals(overridingTogether)) {
            Set<String> different = new TreeSet<>(overridingAlone);
            different.removeAll(overridingTogether);
            boolean isOnlyAlone = !different.isEmpty();
            if (!isOnlyAlone) {
                different.addAll(overridingTogether);
                different.removeAll(overridingAlone);
            }
            return new Difference(
                    null,
                    "this holds only when " + (isOnlyAlone ? "it is compiled alone" : "all code is compiled together")
                            + ": " + different.iterator().next());
        }
        return null;
    }
}
