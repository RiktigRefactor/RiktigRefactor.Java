package io.github.riktigrefactor.java.cases;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.extractmethod.ExtractMethod;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Tries Extract Method on every expression and every run of up to three statements of the programs in
 * {@code src/test/every-place} and of the input programs of the test cases, where features meet that no single case
 * combines, and checks that every program it accepts to change still
 * compiles and behaves the same: it throws the same, or not at all, and prints the same.
 * It is slow, so it runs only when {@code RIKTIG_EVERY_PLACE} is set: to {@code 1} for every case, or to a part of
 * a path under {@code src/test}, such as {@code every-place} or {@code cases/extract-method/statements}, for the programs
 * whose path contains it.
 */
@EnabledIfEnvironmentVariable(named = "RIKTIG_EVERY_PLACE", matches = ".+")
class ExtractMethodEveryPlaceTests {
    private static final int LONGEST_SELECTION = 3;
    private static final String NEW_NAME = "everyPlaceExtracted";

    /** Larger programs, one per directory, that combine many features and print what they compute. */
    private static final Path PROGRAMS = Path.of("src", "test", "every-place");

    @TestFactory
    Stream<DynamicTest> everyPlace() throws IOException {
        String filter = System.getenv("RIKTIG_EVERY_PLACE");
        List<Path> directories = new ArrayList<>();
        try (Stream<Path> paths = Stream.concat(Files.list(PROGRAMS), Files.walk(CaseTests.CASES))) {
            paths.filter(p -> p.startsWith(PROGRAMS) || Files.isRegularFile(p.resolve("case.json")))
                    .filter(p -> "1".equals(filter) || name(p).contains(filter))
                    .sorted()
                    .forEach(directories::add);
        }
        assertTrue(!directories.isEmpty(), "Nothing matches RIKTIG_EVERY_PLACE=" + filter);
        return directories.stream().map(directory -> DynamicTest.dynamicTest(name(directory), () -> check(directory)));
    }

    private static String name(Path directory) {
        return Path.of("src", "test").relativize(directory).toString().replace('\\', '/');
    }

    private static void check(Path directory) throws IOException {
        Map<String, String> input = directory.startsWith(PROGRAMS)
                ? Case.readFiles(directory)
                : Case.load(CaseTests.CASES, directory).input();
        String before = ProgramRunner.behavior(input);
        List<String> changed = new ArrayList<>();
        int places = 0;
        int accepted = 0;
        for (var file : input.entrySet()) {
            String text = file.getValue();
            for (int[] place : selections(file.getKey(), text)) {
                places++;
                String selected =
                        file.getKey() + " " + place[0] + "-" + place[1] + ": " + text.substring(place[0], place[1]);
                Outcome outcome;
                try {
                    outcome = ExtractMethod.run(input, file.getKey(), place[0], place[1], NEW_NAME);
                } catch (RuntimeException e) {
                    changed.add(selected + "\n    crashed: " + e);
                    continue;
                }
                if (!(outcome instanceof Outcome.Success success)) {
                    continue;
                }
                accepted++;
                String after = ProgramRunner.behavior(TextEdit.apply(input, success.edits()));
                if (!after.equals(before)) {
                    changed.add(selected + "\n    before: " + before + "\n    after: " + after);
                }
            }
        }
        System.out.println(directory + ": " + accepted + " of " + places + " places accepted.");
        assertNull(changed.isEmpty() ? null : String.join("\n", changed), "Extract Method changed behavior");
    }

    /** Every expression, and every run of up to {@link #LONGEST_SELECTION} statements of a block or a case. */
    private static Set<int[]> selections(String name, String text) {
        JavaFileObject source = new SimpleJavaFileObject(URI.create("mem:///" + name), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return text;
            }
        };
        JavacTask task = (JavacTask) ToolProvider.getSystemJavaCompiler()
                .getTask(null, null, diagnostic -> {}, List.of("-proc:none"), null, List.of(source));
        CompilationUnitTree unit;
        try {
            unit = task.parse().iterator().next();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        SourcePositions positions = Trees.instance(task).getSourcePositions();
        Set<List<Integer>> spans = new LinkedHashSet<>();
        new TreeScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree instanceof ExpressionTree) {
                    spans.add(List.of(start(tree), end(tree)));
                }
                if (tree instanceof BlockTree block) {
                    addRuns(block.getStatements());
                }
                if (tree instanceof CaseTree caseTree && caseTree.getStatements() != null) {
                    addRuns(caseTree.getStatements());
                }
                return super.scan(tree, unused);
            }

            private void addRuns(List<? extends StatementTree> statements) {
                for (int first = 0; first < statements.size(); first++) {
                    for (int last = first; last < Math.min(statements.size(), first + LONGEST_SELECTION); last++) {
                        spans.add(List.of(start(statements.get(first)), end(statements.get(last))));
                    }
                }
            }

            private int start(Tree tree) {
                return (int) positions.getStartPosition(unit, tree);
            }

            private int end(Tree tree) {
                return (int) positions.getEndPosition(unit, tree);
            }
        }.scan(unit, null);
        Set<int[]> result = new LinkedHashSet<>();
        for (List<Integer> span : spans) {
            if (span.get(0) >= 0 && span.get(1) > span.get(0)) {
                result.add(new int[] {span.get(0), span.get(1)});
            }
        }
        return result;
    }
}
