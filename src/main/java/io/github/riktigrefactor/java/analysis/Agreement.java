package io.github.riktigrefactor.java.analysis;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Whether code means the same in two compilations: of a whole program, and of some of its files alone, where the rest
 * of the program is seen as class files.
 */
public final class Agreement {
    /**
     * A later version of the JDK can override a method in a class that inherited it. It is still the same method to
     * the code that calls it.
     */
    private static final Pattern MEMBER_OF_THE_JDK = Pattern.compile("(METHOD|FIELD) type java\\.[\\w.]+#");

    /** The types of its parameters can be written in another way there, such as those of Properties.putAll. */
    private static final Pattern PARAMETERS_OF_A_METHOD_OF_THE_JDK =
            Pattern.compile("(METHOD of the JDK#[^ ]* : )(?:<.*>)?\\(.*\\)");

    private Agreement() {}

    /** What each file has another meaning for: a description of each place, by a key that tells the place. */
    public record Differences(Map<String, Map<String, String>> byFile, Set<String> overriding) {
        public static final Differences NONE = new Differences(Map.of(), Set.of());

        /** One in the file, or null. */
        public String in(String file) {
            Map<String, String> found = byFile.get(file);
            return found == null ? null : found.values().iterator().next();
        }

        /** The first file where these are not the same as others, in files that both have the same text of; or null. */
        public String firstFileThatDiffersFrom(Differences others, Set<String> changedFiles) {
            Set<String> files = new TreeSet<>(byFile.keySet());
            files.addAll(others.byFile.keySet());
            files.removeAll(changedFiles);
            return files.stream()
                    .filter(file -> !byFile.getOrDefault(file, Map.of()).equals(others.byFile.get(file)))
                    .findFirst()
                    .orElse(null);
        }
    }

    /**
     * @param edits what the texts of the compilations were made with. Where other files name a declaration, it is
     *     described by where it was before them, so that differences before and after can be compared.
     */
    public static Differences differences(
            Compilation whole, Compilation part, Set<String> files, List<TextEdit> edits) {
        Map<String, List<TextEdit>> editsByFile = TextEdit.byFile(edits);
        Set<String> edited = new HashSet<>(files);
        edited.retainAll(editsByFile.keySet());
        Set<String> others = new HashSet<>(files);
        others.removeAll(edited);
        Bindings inWhole = Bindings.seenFrom(whole, editsByFile, files);
        Bindings inPart = Bindings.seenFrom(part, editsByFile, files);
        Map<String, Bindings.Binding> alone = inPart.record(true, others);
        Map<String, Bindings.Binding> together = inWhole.record(true, others);
        // In an edited file, every name counts, also those in the new text.
        alone.putAll(Bindings.seenFrom(part, Map.of(), files).record(true, edited));
        together.putAll(Bindings.seenFrom(whole, Map.of(), files).record(true, edited));
        Set<String> places = new TreeSet<>(alone.keySet());
        places.addAll(together.keySet());
        Map<String, Map<String, String>> byFile = new HashMap<>();
        for (String place : places) {
            Bindings.Binding one = alone.get(place);
            Bindings.Binding other = together.get(place);
            String meaningAlone = one == null ? "nothing" : one.binding();
            String meaningTogether = other == null ? "nothing" : other.binding();
            if (!withoutClassOfTheJdk(meaningAlone).equals(withoutClassOfTheJdk(meaningTogether))) {
                Bindings.Binding known = one == null ? other : one;
                String name = part.sources.get(known.file()).substring((int) known.start(), (int) known.end());
                byFile.computeIfAbsent(known.file(), file -> new TreeMap<>())
                        .put(
                                place,
                                "'" + (name.length() > 80 ? name.substring(0, 80) + "..." : name) + "' is "
                                        + meaningAlone + " there, but " + meaningTogether
                                        + " when all code is compiled together");
            }
        }
        Set<String> overriding = Overriding.in(part, inPart, files);
        Set<String> overridingTogether = Overriding.in(whole, inWhole, files);
        Set<String> onlyInOne = new TreeSet<>(overriding);
        onlyInOne.removeAll(overridingTogether);
        overridingTogether.removeAll(overriding);
        onlyInOne.addAll(overridingTogether);
        return new Differences(byFile, onlyInOne);
    }

    private static String withoutClassOfTheJdk(String meaning) {
        String withoutClass = MEMBER_OF_THE_JDK.matcher(meaning).replaceAll("$1 of the JDK#");
        return PARAMETERS_OF_A_METHOD_OF_THE_JDK.matcher(withoutClass).replaceAll("$1");
    }
}
