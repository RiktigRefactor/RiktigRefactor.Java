package io.github.riktigrefactor.java.analysis;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Says in words what a {@link Bindings.Binding} records, for a message that a user reads. */
public final class Meaning {
    private static final Pattern IN_THE_SOURCE =
            Pattern.compile("source (?<file>.*) (?<kind>[A-Z_]+) [A-Z_]+ (?<start>-?\\d+)-(?<end>-?\\d+)");
    private static final Pattern NEW = Pattern.compile("inserted (?<kind>[A-Z_]+) (?<name>.*)");
    private static final Pattern MEMBER = Pattern.compile("(?<kind>[A-Z_]+) (?<owner>.*)#(?<name>[^#]*)");
    private static final Pattern OVERRIDING =
            Pattern.compile("in (?<type>.*?), (?<method>.*) overrides (?<overridden>.*)");
    private static final String TYPE = " : ";

    private Meaning() {}

    /**
     * How the meaning of code changes, such as "'total' would refer to the new method 'total' instead of the method
     * 'total' of Main.java".
     *
     * @param sources the texts that the positions in the bindings are of
     */
    static String change(String code, String before, String after, Map<String, String> sources) {
        String quoted = "'" + shortened(code) + "'";
        if (after == null) {
            return quoted + " would no longer be there as it was";
        }
        String elementBefore = element(before);
        String elementAfter = element(after);
        if (elementBefore.equals(elementAfter)) {
            return quoted + " would have the type " + type(after) + " instead of " + type(before);
        }
        String wordsBefore = words(elementBefore, sources);
        String wordsAfter = words(elementAfter, sources);
        return wordsBefore.equals(wordsAfter)
                ? quoted + " would refer to another declaration than " + wordsBefore
                : quoted + " would refer to " + wordsAfter + " instead of " + wordsBefore;
    }

    /** What {@link Overriding} records, such as "in the class 'Shop' declared in Shop.java, the method ... overrides ...". */
    public static String overriding(String fact, Map<String, String> sources) {
        Matcher parts = OVERRIDING.matcher(fact);
        return parts.matches()
                ? "in " + words(parts.group("type"), sources) + ", " + words(parts.group("method"), sources)
                        + " overrides " + words(parts.group("overridden"), sources)
                : "a method overrides another";
    }

    /** How the meaning of code differs between two compilations; null where it is not compiled. */
    static String difference(String code, String alone, String together) {
        String wordsAlone = alone == null ? "nothing" : words(element(alone), Map.of());
        String wordsTogether = together == null ? "nothing" : words(element(together), Map.of());
        String quoted = "'" + shortened(code) + "'";
        if (!wordsAlone.equals(wordsTogether)) {
            return quoted + " refers to " + wordsAlone + " there, but to " + wordsTogether
                    + " when all code is compiled together";
        }
        if (alone != null && together != null && !type(alone).equals(type(together))) {
            return quoted + " has the type " + type(alone) + " there, but " + type(together)
                    + " when all code is compiled together";
        }
        return quoted + " refers to another declaration there than when all code is compiled together";
    }

    private static String shortened(String code) {
        String line = code.strip().replaceAll("\\s+", " ");
        return line.length() > 80 ? line.substring(0, 80) + "..." : line;
    }

    private static String element(String binding) {
        int type = binding.indexOf(TYPE);
        return type < 0 ? binding : binding.substring(0, type);
    }

    private static String type(String binding) {
        int type = binding.indexOf(TYPE);
        return type < 0 ? "nothing" : binding.substring(type + TYPE.length()).split(" ; ", 2)[0];
    }

    public static String words(String element, Map<String, String> sources) {
        if (element.isBlank()) {
            return "nothing";
        }
        if (element.startsWith("package ")) {
            return "the " + element;
        }
        if (element.startsWith("type ")) {
            return "the class " + element.substring("type ".length());
        }
        Matcher inTheSource = IN_THE_SOURCE.matcher(element);
        if (inTheSource.matches()) {
            String file = inTheSource.group("file");
            String name = name(
                    sources.get(file),
                    Integer.parseInt(inTheSource.group("start")),
                    Integer.parseInt(inTheSource.group("end")));
            String kind = kind(inTheSource.group("kind"));
            return name == null
                    ? article(kind) + " " + kind + " declared in " + file
                    : "the " + kind + " '" + name + "' declared in " + file;
        }
        Matcher isNew = NEW.matcher(element);
        if (isNew.matches()) {
            return "the new " + kind(isNew.group("kind")) + " '" + isNew.group("name") + "'";
        }
        Matcher member = MEMBER.matcher(element);
        if (member.matches()) {
            String owner = words(member.group("owner"), sources);
            return "the " + kind(member.group("kind")) + " '" + member.group("name") + "'"
                    + ("nothing".equals(owner) ? "" : " of " + owner);
        }
        return "another declaration";
    }

    private static String name(String text, int start, int end) {
        if (text == null || start < 0 || end > text.length() || start >= end) {
            return null;
        }
        String name = text.substring(start, end);
        return name.chars().allMatch(Character::isJavaIdentifierPart) ? name : null;
    }

    private static String article(String kind) {
        return "aeiou".indexOf(kind.charAt(0)) >= 0 ? "an" : "a";
    }

    private static String kind(String kind) {
        return switch (kind) {
            case "EXCEPTION_PARAMETER", "RESOURCE_VARIABLE", "BINDING_VARIABLE", "LOCAL_VARIABLE" -> "local variable";
            case "ANNOTATION_TYPE" -> "annotation interface";
            default -> kind.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        };
    }
}
