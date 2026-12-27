package io.github.riktigrefactor.java.corpus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refactorings;
import io.github.riktigrefactor.java.protocol.UnifiedDiff;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Repeats the attacks of earlier adversarial passes; see docs/corpus.md.
 * It runs only when {@code RIKTIG_CORPUS} is set: to {@code 1} for every program, or to a part of the path of some.
 */
@EnabledIfEnvironmentVariable(named = "RIKTIG_CORPUS", matches = ".+")
class CorpusTests {
    private static final Path CORPUS = Path.of("src", "test", "corpus");
    private static final Path APPROVED = CORPUS.resolve("verdicts.approved.txt");
    private static final Path RECEIVED = CORPUS.resolve("verdicts.received.txt");

    /** Markdown for the summary of the workflow. */
    private static final Path FAILURES = Path.of("target", "corpus-failures.md");

    @TempDir
    Path temporary;

    @BeforeEach
    void startClean() throws IOException {
        System.setProperty("riktig.cache", temporary.resolve("cache").toString());
        Files.deleteIfExists(FAILURES);
        Files.deleteIfExists(RECEIVED);
    }

    @AfterEach
    void useTheOwnCacheAgain() {
        System.clearProperty("riktig.cache");
    }

    @TestFactory
    Stream<DynamicTest> attacks() throws IOException {
        String filter = System.getenv("RIKTIG_CORPUS");
        List<AttackProgram> programs = new ArrayList<>();
        for (Path file : ProgramBehavior.filesIn(CORPUS)) {
            if (file.toString().endsWith(".java")) {
                AttackProgram program = AttackProgram.read(CORPUS, file);
                if ("1".equals(filter) || program.name().contains(filter)) {
                    programs.add(program);
                }
            }
        }
        assertFalse(programs.isEmpty(), "Nothing matches RIKTIG_CORPUS=" + filter);
        List<String> verdicts = new ArrayList<>();
        return Stream.concat(
                programs.stream()
                        .map(program -> DynamicTest.dynamicTest(program.name(), () -> attack(program, verdicts))),
                Stream.of(DynamicTest.dynamicTest("verdicts", () -> compareVerdicts(programs, verdicts))));
    }

    private void attack(AttackProgram program, List<String> verdicts) throws IOException, InterruptedException {
        // Some programs keep a file in the directory around theirs, for the changed program to read.
        Path directory = temporary.resolve(program.name());
        Path original = directory.resolve("before");
        program.writeTo(original);
        String before = ProgramBehavior.of(program, original);
        assertTrue(before.startsWith("exit code 0\n"), () -> program.name() + " is a bad test: " + before);

        List<String> changed = new ArrayList<>();
        // The same directory each time, so that the tool builds a project only once.
        Path workspace = directory.resolve("after");
        for (AttackProgram.Attack attack : program.attacks()) {
            delete(workspace);
            program.writeTo(workspace);
            String title = program.name() + " " + attack.id() + " " + attack.refactoring();
            String limitation = program.limitations().get(attack.id());
            Refactorings.Result result;
            try {
                result = Refactorings.run(program.request(attack, workspace), "experimental", false, message -> {});
                if (result.outcome() instanceof Outcome.Refused refused) {
                    verdicts.add(title + ": refused, " + refused.reason().code());
                    continue;
                }
                result.apply();
            } catch (InputException | RuntimeException e) {
                changed.add(title);
                report(program, title, "The tool failed: " + e, "");
                continue;
            }
            String after = ProgramBehavior.of(program, workspace);
            if (after.equals(before)) {
                verdicts.add(title + ": accepted");
            } else if (limitation != null && !after.startsWith(ProgramBehavior.DOES_NOT_COMPILE)) {
                verdicts.add(title + ": accepted, changes behavior, a documented limitation");
            } else {
                changed.add(title);
                String diff =
                        UnifiedDiff.of(result.workspace().sources(), ((Outcome.Success) result.outcome()).edits());
                report(program, title, "Before:\n" + before + "\nAfter:\n" + after, diff);
            }
        }
        delete(directory);
        assertEquals(List.of(), changed, "CORRECTNESS BUG: these attacks change behavior; see " + FAILURES);
    }

    private static void compareVerdicts(List<AttackProgram> programs, List<String> verdicts) throws IOException {
        Set<String> approved = new TreeSet<>(Files.exists(APPROVED) ? Files.readAllLines(APPROVED) : List.<String>of());
        Set<String> received = new TreeSet<>(approved);
        for (AttackProgram program : programs) {
            received.removeIf(verdict -> verdict.startsWith(program.name() + " "));
        }
        received.addAll(verdicts);
        if (received.equals(approved)) {
            return;
        }
        Files.write(RECEIVED, received);
        List<String> differences = new ArrayList<>();
        approved.stream().filter(v -> !received.contains(v)).forEach(v -> differences.add("- " + v));
        received.stream().filter(v -> !approved.contains(v)).forEach(v -> differences.add("+ " + v));
        String text = String.join("\n", differences);
        append("## Verdicts that differ\n\n```diff\n" + text + "\n```\n\n");
        fail("Review the differences, then replace " + APPROVED + " with " + RECEIVED + ":\n" + text);
    }

    private static void report(AttackProgram program, String title, String result, String diff) throws IOException {
        System.out.println(title + "\n" + result + "\n" + diff);
        append("## " + title + "\n\n```text\n" + result + "\n```\n\n```diff\n" + diff
                + "\n```\n\nThe program:\n\n```java\n" + Files.readString(CORPUS.resolve(program.name() + ".java"))
                + "\n```\n\n");
    }

    private static void append(String markdown) throws IOException {
        Files.writeString(FAILURES, markdown, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    static void delete(Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (Stream<Path> files = Files.walk(directory)) {
                for (Path file :
                        files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
    }
}
