package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.analysis.DeclaredNames;
import io.github.riktigrefactor.java.analysis.SourceTypes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Classes that a module has several versions of, such as for a jar with one for each release of Java. When only one of
 * them is in the program, code can run with another one, which has to have the same members and supertypes.
 */
final class OtherVersions {
    private OtherVersions() {}

    /**
     * A refusal when a class whose members the edits take away, add or give another shape, or one that inherits them,
     * has a version outside the program; otherwise null.
     *
     * @param program the sources that the refactoring worked on
     */
    static Outcome refusal(Workspace workspace, Map<String, String> program, Collection<DeclaredNames> changed) {
        Set<String> owners = new HashSet<>();
        for (DeclaredNames names : changed) {
            names.types().forEach(type -> owners.add(type.qualifiedName()));
            names.members().stream()
                    .filter(member -> !member.isPrivate())
                    .forEach(member -> owners.add(member.owner().qualifiedName()));
        }
        List<String> otherFiles = workspace.otherFiles().stream()
                .filter(file -> file.endsWith(".java") && !program.containsKey(file))
                .toList();
        if (owners.isEmpty() || otherFiles.isEmpty()) {
            return null;
        }
        Map<String, String> fileOfType = SourceTypes.filesOfThoseThatInherit(program, owners);
        Map<String, String> suspects = new HashMap<>();
        for (String file : otherFiles) {
            String text = workspace.textOf(file);
            if (fileOfType.keySet().stream()
                    .anyMatch(type -> text.contains(type.substring(type.lastIndexOf('.') + 1)))) {
                suspects.put(file, text);
            }
        }
        for (var suspect : suspects.entrySet()) {
            for (DeclaredNames.Type type : DeclaredNames.of(Map.of(suspect.getKey(), suspect.getValue()))
                    .types()) {
                String file = fileOfType.get(type.qualifiedName());
                if (file != null
                        && moduleOf(workspace.root(), file).equals(moduleOf(workspace.root(), suspect.getKey()))) {
                    return Outcome.refuse(
                            RefusalCodes.SEPARATE_COMPILATIONS,
                            "This file has another version of " + type.qualifiedName()
                                    + ", whose members the change would alter or which inherits them, and the build"
                                    + " compiles the two apart.",
                            suspect.getKey(),
                            0,
                            0);
                }
            }
        }
        return null;
    }

    /** The innermost directory with a build file. */
    private static Path moduleOf(Path root, String file) {
        Path directory = root.resolve(file).normalize().getParent();
        while (directory != null && directory.startsWith(root) && !directory.equals(root)) {
            if (Files.exists(directory.resolve("pom.xml"))
                    || Files.exists(directory.resolve("build.gradle"))
                    || Files.exists(directory.resolve("build.gradle.kts"))) {
                return directory;
            }
            directory = directory.getParent();
        }
        return root;
    }
}
