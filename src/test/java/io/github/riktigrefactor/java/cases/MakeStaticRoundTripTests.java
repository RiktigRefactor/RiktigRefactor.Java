package io.github.riktigrefactor.java.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.converttoinstance.ConvertToInstanceMethod;
import io.github.riktigrefactor.java.makestatic.MakeMethodStatic;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Convert to Instance Method undoes Make Method Static, or refuses: the specification asks for both in a row. */
class MakeStaticRoundTripTests {
    private static final Pattern STATIC_METHOD_WITH_A_RECEIVER =
            Pattern.compile("static [^(;\\n]*?(?<name>\\w+)\\([\\w.<>]+ (?<receiver>\\w+)");

    @Test
    void theInverseKeepsBehaviorOrRefuses() throws IOException {
        List<String> undone = new ArrayList<>();
        List<Path> directories;
        try (Stream<Path> paths = Files.list(CaseTests.CASES.resolve("make-method-static/basic"))) {
            directories = paths.sorted().toList();
        }
        for (Path directory : directories) {
            Case testCase = Case.load(CaseTests.CASES, directory);
            String name = nameAt(testCase.input().get(testCase.markedFile()), testCase.selectionStart());
            Map<String, String> made = applied(
                    testCase.input(),
                    MakeMethodStatic.run(testCase.input(), testCase.markedFile(), testCase.selectionStart(), null));
            Matcher method = STATIC_METHOD_WITH_A_RECEIVER.matcher(made.get(testCase.markedFile()));
            while (method.find() && !method.group("name").equals(name)) {}
            Outcome back = ConvertToInstanceMethod.run(
                    made, testCase.markedFile(), method.start("name"), method.group("receiver"));
            if (back instanceof Outcome.Success) {
                assertNull(ProgramRunner.failure(applied(made, back)), directory.toString());
                undone.add(directory.getFileName().toString());
            }
        }
        assertEquals(List.of("fields-calls-and-this", "method-of-a-test-case", "unbound-method-reference"), undone);
    }

    private static String nameAt(String text, int start) {
        Matcher name = Pattern.compile("\\w+").matcher(text);
        assertTrue(name.find(start));
        return name.group();
    }

    private static Map<String, String> applied(Map<String, String> sources, Outcome outcome) {
        return TextEdit.apply(sources, ((Outcome.Success) outcome).edits());
    }
}
