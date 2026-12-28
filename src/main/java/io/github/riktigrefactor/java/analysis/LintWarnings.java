package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.Tree;
import io.github.riktigrefactor.java.Outcome;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The warnings that the compiler gives with {@code -Xlint:all}. New code can bring one that a {@code @SuppressWarnings}
 * covered where the code was; it gets one of its own, so that a build that treats warnings as errors still compiles.
 */
public final class LintWarnings {
    /** The compiler gives the category, which is what {@code @SuppressWarnings} takes, only in the whole text. */
    private static final Pattern CATEGORY = Pattern.compile(": \\[([a-z-]+)] ");

    private LintWarnings() {}

    /** A part of a file. */
    public record Range(String file, long start, long end) {
        boolean contains(Range other) {
            return file.equals(other.file) && start <= other.start && other.end <= end;
        }
    }

    record Warning(String category, Range place) {}

    /** What a refactoring did, and the warnings that it added, which only a success has to tell. */
    public record Attempt(Outcome outcome, Supplier<List<String>> added) {}

    /** Refactors, and if that added warnings, refactors again, suppressing them. */
    public static Outcome suppressingAdded(Function<List<String>, Attempt> refactoring) {
        Attempt first = refactoring.apply(List.of());
        if (!(first.outcome() instanceof Outcome.Success)) {
            return first.outcome();
        }
        List<String> added = first.added().get();
        return added.isEmpty() ? first.outcome() : refactoring.apply(added).outcome();
    }

    /** The categories of the warnings in the new code of which the code that it replaces has none. */
    public static List<String> added(
            Compilation original, Range replaced, Map<String, String> edited, Collection<Range> added) {
        Set<String> categories = categoriesIn(Program.of(edited), added);
        if (!categories.isEmpty()) {
            categories.removeAll(categoriesIn(original.program, List.of(replaced)));
        }
        return List.copyOf(categories);
    }

    /** Whether the warnings of the categories that the member has are all in one part of it. */
    public static boolean areAllIn(Map<String, String> sources, Range member, Range part, List<String> categories) {
        return in(Program.of(sources), List.of(member)).stream()
                .filter(warning -> categories.contains(warning.category()))
                .allMatch(warning -> part.contains(warning.place()));
    }

    private static Set<String> categoriesIn(Program program, Collection<Range> ranges) {
        return in(program, ranges).stream().map(Warning::category).collect(Collectors.toCollection(TreeSet::new));
    }

    static List<Warning> in(Program program, Collection<Range> ranges) {
        return program.lintWarnings().stream()
                .filter(warning -> ranges.stream().anyMatch(range -> range.contains(warning.place())))
                .toList();
    }

    static String categoryOf(String wholeText) {
        Matcher category = CATEGORY.matcher(wholeText);
        return category.find() ? category.group(1) : null;
    }

    /** Where the new text of one of the edits is in the result. */
    public static Range placeOf(TextEdit edit, List<TextEdit> edits) {
        long start = edit.start() + shiftBefore(edit, edits);
        return new Range(edit.file(), start, start + edit.newText().length());
    }

    private static long shiftBefore(TextEdit edit, List<TextEdit> edits) {
        return edits.stream()
                .filter(other -> other.file().equals(edit.file()) && other != edit && other.start() < edit.start())
                .mapToLong(LintWarnings::growth)
                .sum();
    }

    /** Where code around edits is in the result; what is inserted right in front of it does not belong to it. */
    public static Range placeOfCodeAround(Range code, List<TextEdit> edits) {
        long before = edits.stream()
                .filter(edit -> edit.file().equals(code.file()) && edit.end() <= code.start())
                .mapToLong(LintWarnings::growth)
                .sum();
        long inside = edits.stream()
                .filter(edit ->
                        edit.file().equals(code.file()) && edit.end() > code.start() && edit.start() <= code.end())
                .mapToLong(LintWarnings::growth)
                .sum();
        return new Range(code.file(), code.start() + before, code.end() + before + inside);
    }

    private static long growth(TextEdit edit) {
        return edit.newText().length() - (long) (edit.end() - edit.start());
    }

    /** The annotation that suppresses warnings of the categories. */
    public static String suppressing(List<String> categories) {
        String names = categories.stream()
                .map(category -> '"' + category.replace("\\", "\\\\").replace("\"", "\\\"") + '"')
                .collect(Collectors.joining(", "));
        return "@SuppressWarnings(" + (categories.size() == 1 ? names : "{" + names + "}") + ")";
    }

    /**
     * The edits that have a declaration suppress warnings of the categories too.
     *
     * @param separator what goes between a new annotation and the declaration
     */
    public static List<TextEdit> suppress(
            Compilation compilation,
            CompilationUnitTree unit,
            ModifiersTree modifiers,
            int declarationStart,
            List<String> categories,
            String separator) {
        String file = compilation.fileOfUnit.get(unit);
        for (AnnotationTree annotation : modifiers.getAnnotations()) {
            String name = annotation.getAnnotationType().toString();
            if (name.equals("SuppressWarnings") || name.equals("java.lang.SuppressWarnings")) {
                return add(compilation, file, unit, annotation, categories);
            }
        }
        return List.of(TextEdit.insert(file, declarationStart, suppressing(categories) + separator));
    }

    private static List<TextEdit> add(
            Compilation compilation,
            String file,
            CompilationUnitTree unit,
            AnnotationTree annotation,
            List<String> categories) {
        ExpressionTree argument = annotation.getArguments().getFirst();
        ExpressionTree value = argument instanceof AssignmentTree named ? named.getExpression() : argument;
        String more = categories.stream().map(category -> '"' + category + '"').collect(Collectors.joining(", "));
        List<TextEdit> edits = new ArrayList<>();
        if (value instanceof NewArrayTree list && !list.getInitializers().isEmpty()) {
            Tree last = list.getInitializers().getLast();
            edits.add(TextEdit.insert(file, (int) compilation.end(unit, last), ", " + more));
        } else if (value instanceof NewArrayTree) {
            edits.add(TextEdit.insert(file, (int) compilation.start(unit, value) + 1, more));
        } else {
            edits.add(TextEdit.insert(file, (int) compilation.start(unit, value), "{"));
            edits.add(TextEdit.insert(file, (int) compilation.end(unit, value), ", " + more + "}"));
        }
        return edits;
    }
}
