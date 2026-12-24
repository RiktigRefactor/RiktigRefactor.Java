package io.github.riktigrefactor.java.analysis;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.util.ElementFilter;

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
    public static Outcome refusalToChange(Compilation compilation, Element member, String file, int at) {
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
        String role = roleOfName(member, name);
        if (role != null) {
            return Outcome.refuse(RefusalCodes.NAME_USED_BY_RUNTIME, role, file, at, at);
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
            if (!HARMLESS_ANNOTATIONS.contains(type) && !Libraries.isReadByCheckingToolsAlone(type)) {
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
        String use = Libraries.useWhenChanged(compilation, member);
        return use == null ? null : Outcome.refuse(RefusalCodes.DYNAMIC_ACCESS, use, file, at, at);
    }

    /** What finds the member when it has this name, by a convention that depends on its class; or null. */
    public static String roleOfName(Element member, String name) {
        if (member.getKind() == ElementKind.METHOD && "provider".equals(name)) {
            for (Element e = member; e != null; e = e.getEnclosingElement()) {
                if (e instanceof ModuleElement module
                        && ElementFilter.providesIn(module.getDirectives()).stream()
                                .anyMatch(provides ->
                                        provides.getImplementations().contains(member.getEnclosingElement()))) {
                    return "ServiceLoader calls a method named 'provider' of a class that the module provides.";
                }
            }
        }
        return null;
    }

    /** What finds the type by a convention that a rename would break or meet; or null. */
    public static String roleOfTypeName(Compilation compilation, TypeElement type, String newName) {
        SourceTypes sourceTypes = new SourceTypes(compilation);
        for (TypeElement declaring : sourceTypes.all) {
            boolean hasNativeMethod = ElementFilter.methodsIn(declaring.getEnclosedElements()).stream()
                    .anyMatch(method -> method.getModifiers().contains(Modifier.NATIVE));
            if (hasNativeMethod && isInOrIs(declaring, type)) {
                return "The native code of a method in '" + declaring.getSimpleName()
                        + "' is found by a name that has the name of this type in it.";
            }
        }
        String oldName = type.getSimpleName().toString();
        boolean isManagementInterface = type.getKind().isInterface()
                && Stream.of(oldName, newName).anyMatch(name -> name.endsWith("MBean") || name.endsWith("MXBean"));
        boolean hasManagementInterface = sourceTypes.supertypes(type).stream()
                .map(supertype -> supertype.getSimpleName().toString())
                .anyMatch(name -> name.equals(oldName + "MBean") || name.equals(newName + "MBean"));
        return isManagementInterface || hasManagementInterface
                ? "JMX finds the interface of a managed class by the names of both, such as HelloMBean for Hello."
                : null;
    }

    private static boolean isInOrIs(Element inner, Element outer) {
        for (Element e = inner; e != null; e = e.getEnclosingElement()) {
            if (e.equals(outer)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFoundByATestFramework(TypeElement type, String name) {
        if (!name.startsWith("test") && !"setUp".equals(name) && !"tearDown".equals(name) && !"suite".equals(name)) {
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
