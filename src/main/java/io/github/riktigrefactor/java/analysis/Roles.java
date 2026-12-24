package io.github.riktigrefactor.java.analysis;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;

/**
 * Members that matter without a reference that names them, by convention (correctness-and-refusal-principles.md
 * #members-with-a-role). Dispatch is checked with {@link Hierarchy}.
 */
public final class Roles {
    private static final Set<String> ENTRY_POINTS = Set.of("main", "premain", "agentmain");

    private static final Set<String> HARMLESS_ANNOTATIONS = Set.of(
            "java.lang.Override",
            "java.lang.Deprecated",
            "java.lang.SuppressWarnings",
            "java.lang.SafeVarargs",
            "java.lang.FunctionalInterface");

    private Roles() {}

    /**
     * The refusal to delete a member, or to give it another signature or container: that could hide it from whatever
     * looks it up, or make that find it. Null when the member has no role.
     */
    public static Outcome refusalToChange(Element member, String file, int at) {
        String name = member.getSimpleName().toString();
        boolean isMethod = member.getKind() == ElementKind.METHOD;
        if (isMethod && ENTRY_POINTS.contains(name)) {
            return Outcome.refuse(
                    RefusalCodes.ENTRY_POINT,
                    "The java launcher finds '" + name + "' by its name, signature and class.",
                    file,
                    at,
                    at);
        }
        if (Names.LOOKED_UP_BY_THE_RUNTIME.contains(name)) {
            return Outcome.refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The Java runtime finds members named '" + name + "' by name (serialization or finalization).",
                    file,
                    at,
                    at);
        }
        if (isMethod && isFoundByATestFramework((TypeElement) member.getEnclosingElement(), name)) {
            return Outcome.refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "A test framework finds '" + name + "' in a TestCase by its name.",
                    file,
                    at,
                    at);
        }
        for (var annotation : member.getAnnotationMirrors()) {
            String type = annotation.getAnnotationType().asElement().toString();
            if (!HARMLESS_ANNOTATIONS.contains(type)) {
                return Outcome.refuse(
                        RefusalCodes.UNKNOWN_ANNOTATION,
                        "The member is annotated with @"
                                + annotation.getAnnotationType().asElement().getSimpleName()
                                + ", by which a framework may find it.",
                        file,
                        at,
                        at);
            }
        }
        return null;
    }

    private static boolean isFoundByATestFramework(TypeElement type, String name) {
        if (!name.startsWith("test")
                && !name.equals("setUp")
                && !name.equals("tearDown")
                && !name.equals("suite")) {
            return false;
        }
        for (var superclass = type.getSuperclass();
                superclass instanceof DeclaredType declared;
                superclass = ((TypeElement) declared.asElement()).getSuperclass()) {
            if (declared.asElement().getSimpleName().contentEquals("TestCase")) {
                return true;
            }
        }
        return false;
    }
}
