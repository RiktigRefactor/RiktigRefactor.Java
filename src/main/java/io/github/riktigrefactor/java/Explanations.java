package io.github.riktigrefactor.java;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The longer guidance on each refusal and warning code. It is read from refusal-codes.md, the repo's one list of the
 * codes, which is part of the jar.
 */
public final class Explanations {
    /** A row of a table of codes: the code, its meaning, and next steps separated by {@code <br>}. */
    private static final Pattern ROW = Pattern.compile("^\\| `([a-z-]+)` \\| (.+?) \\| (.+?) \\|$");

    private static final Map<String, Map<String, Object>> BY_CODE = read();

    private Explanations() {}

    /** The codes that have an explanation, in the order of the list. */
    public static List<String> codes() {
        return List.copyOf(BY_CODE.keySet());
    }

    /** The {@code code}, {@code meaning} and {@code nextSteps} of a code, or null when the tool does not have it. */
    public static Map<String, Object> of(String code) {
        return BY_CODE.get(code);
    }

    private static Map<String, Map<String, Object>> read() {
        String list;
        try (var resource = Explanations.class.getResourceAsStream("/refusal-codes.md")) {
            list = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, Map<String, Object>> byCode = new LinkedHashMap<>();
        for (String line : list.lines().toList()) {
            var row = ROW.matcher(line.stripTrailing());
            if (!row.matches()) {
                continue;
            }
            String code = row.group(1);
            String meaning = row.group(2);
            List<String> nextSteps = new ArrayList<>(List.of(row.group(3).split("<br>")));
            // A code that is both a refusal and a warning has a row in each table.
            Map<String, Object> earlier = byCode.get(code);
            if (earlier != null) {
                meaning = earlier.get("meaning") + " As a warning: " + meaning;
                @SuppressWarnings("unchecked")
                List<String> steps = new ArrayList<>((List<String>) earlier.get("nextSteps"));
                nextSteps.stream().filter(step -> !steps.contains(step)).forEach(steps::add);
                nextSteps = steps;
            }
            Map<String, Object> explanation = new LinkedHashMap<>();
            explanation.put("code", code);
            explanation.put("meaning", meaning);
            explanation.put("nextSteps", List.copyOf(nextSteps));
            byCode.put(code, explanation);
        }
        return byCode;
    }
}
