package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;

/**
 * The parts that a build would compile apart, in a workspace without a build file, told by where the files are: a build compiles
 * {@code src/main/java} without {@code src/test/java}, and one module without those that depend on it, though the tool
 * compiles them all together.
 */
final class SourceSets {
    private static final Pattern CONVENTIONAL_ROOT = Pattern.compile("((?:.*/)?src/)([^/]+)/[^/]+/");

    /** Code of the source set {@code from} uses a declaration of the source set {@code to}. */
    private record Use(String from, String to) {
        /** A build gives every other source set of a module what its main one declares. */
        boolean isAlwaysPossible() {
            return from.equals(to)
                    || to.endsWith("src/main") && from.startsWith(to.substring(0, to.length() - "main".length()));
        }
    }

    private SourceSets() {}

    /** What the edits make a source set use that none of its code used before, or null. */
    static String newUse(Compilation original, Compilation edited, Collection<String> editedFiles) {
        if (!CompilerSettings.JDK_ALONE.equals(original.program.settings())) {
            // The build has told how it compiles, and the edits are checked in each of its parts.
            return null;
        }
        long sets = original.unitsByFile.values().stream()
                .map(unit -> of(original, unit))
                .distinct()
                .count();
        if (sets < 2) {
            return null;
        }
        Set<Use> uses = usesIn(edited, editedFiles);
        uses.removeIf(Use::isAlwaysPossible);
        if (!uses.isEmpty()) {
            uses.removeAll(usesIn(original, original.unitsByFile.keySet()));
        }
        return uses.stream()
                .findFirst()
                .map(use -> "code in " + use.from() + " would use a declaration in " + use.to()
                        + ", which no code there does yet, so the build may not make it available")
                .orElse(null);
    }

    private static Set<Use> usesIn(Compilation compilation, Collection<String> files) {
        Set<Use> uses = new HashSet<>();
        for (Map.Entry<String, CompilationUnitTree> entry : compilation.unitsByFile.entrySet()) {
            CompilationUnitTree unit = entry.getValue();
            String from = of(compilation, unit);
            if (from == null || !files.contains(entry.getKey())) {
                continue;
            }
            new TreePathScanner<Void, Void>() {
                @Override
                public Void scan(Tree tree, Void unused) {
                    Element element =
                            tree == null ? null : compilation.trees.getElement(new TreePath(getCurrentPath(), tree));
                    if (element != null && element.getKind() != ElementKind.PACKAGE) {
                        TreePath declaration = compilation.trees.getPath(element);
                        String to = declaration == null ? null : of(compilation, declaration.getCompilationUnit());
                        if (to != null) {
                            uses.add(new Use(from, to));
                        }
                    }
                    return super.scan(tree, unused);
                }
            }.scan(new TreePath(unit), null);
        }
        return uses;
    }

    /** The source set of a file, or null when its directory is not the one that its package names. */
    private static String of(Compilation compilation, CompilationUnitTree unit) {
        String file = compilation.fileOfUnit.get(unit);
        String directory = file.substring(0, file.lastIndexOf('/') + 1);
        String packageDirectory = unit.getPackageName() == null
                ? ""
                : unit.getPackageName().toString().replace('.', '/') + "/";
        if (!("/" + directory).endsWith("/" + packageDirectory)) {
            return null;
        }
        String root = directory.substring(0, directory.length() - packageDirectory.length());
        Matcher conventional = CONVENTIONAL_ROOT.matcher(root);
        return conventional.matches() ? conventional.group(1) + conventional.group(2) : root;
    }
}
