package io.github.riktigrefactor.java.analysis;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

/** Every "in type T, method m overrides method o" fact about the workspace, described so it can be compared across a rename. */
public final class Overriding {
    private final Compilation compilation;
    private final Bindings bindings;

    private Overriding(Compilation compilation, Bindings bindings) {
        this.compilation = compilation;
        this.bindings = bindings;
    }

    /** An overriding that the edits would add or, failing that, remove; null when they change none. */
    public static String change(Compilation original, Verification verification) {
        Set<String> before = new Overriding(original, Bindings.of(original, Map.of())).pairs();
        Set<String> after =
                new Overriding(verification.edited, Bindings.of(verification.edited, verification.editsByFile)).pairs();
        if (before.equals(after)) {
            return null;
        }
        Set<String> changed = new TreeSet<>(after);
        changed.removeAll(before);
        if (changed.isEmpty()) {
            changed = new TreeSet<>(before);
            changed.removeAll(after);
        }
        return Meaning.overriding(changed.iterator().next(), original.sources);
    }

    /** The facts about the types that some files declare. */
    static Set<String> in(Compilation compilation, Bindings bindings, Set<String> files) {
        return new Overriding(compilation, bindings).pairs(files, false);
    }

    private Set<String> pairs() {
        return pairs(compilation.unitsByFile.keySet(), true);
    }

    /** @param knowsAllSources whether a supertype without source is one of a library */
    private Set<String> pairs(Set<String> files, boolean knowsAllSources) {
        SourceTypes sourceTypes = new SourceTypes(compilation);
        Set<String> result = new TreeSet<>();
        for (TypeElement type : sourceTypes.all) {
            if (!files.contains(
                    compilation.fileOfUnit.get(compilation.pathTo(type).getCompilationUnit()))) {
                continue;
            }
            Set<TypeElement> supertypes = sourceTypes.supertypes(type);
            // An inherited library method can implement a method of an interface in the workspace.
            List<TypeElement> supertypesInSource =
                    supertypes.stream().filter(sourceTypes::isInSource).toList();
            for (Element member : compilation.elements.getAllMembers(type)) {
                if (member.getKind() != ElementKind.METHOD) {
                    continue;
                }
                ExecutableElement method = (ExecutableElement) member;
                for (TypeElement supertype :
                        !knowsAllSources || sourceTypes.isInSource(member) ? supertypes : supertypesInSource) {
                    for (ExecutableElement overridden : SourceTypes.methodsNamed(supertype, method.getSimpleName())) {
                        if (overridden != method && compilation.elements.overrides(method, overridden, type)) {
                            result.add("in " + bindings.elementKey(type) + ", " + bindings.elementKey(method)
                                    + " overrides " + bindings.elementKey(overridden));
                        }
                    }
                }
            }
        }
        return result;
    }
}
