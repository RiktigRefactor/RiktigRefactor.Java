package io.github.riktigrefactor.java.analysis;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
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

    /** What java.beans adds to the name of a bean, and the type that a class of such a name then has. */
    private static final Map<String, String> BEAN_COMPANIONS =
            Map.of("BeanInfo", "java.beans.BeanInfo", "Editor", "java.beans.PropertyEditor");

    private Roles() {}

    /** Whether nothing finds a declaration by the annotation. */
    static boolean isHarmless(Element annotation) {
        return HARMLESS_ANNOTATIONS.contains(annotation.toString());
    }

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
        for (var annotation : member.getAnnotationMirrors()) {
            Element type = annotation.getAnnotationType().asElement();
            // What a library or framework does with an annotation is not accounted for. The program and the JDK can
            // look for theirs too.
            if (!isHarmless(type) && !Libraries.isOfALibrary(compilation, type)) {
                return Outcome.refuse(
                        RefusalCodes.UNKNOWN_ANNOTATION,
                        "The member is annotated with @" + type.getSimpleName()
                                + ", by which code of the program or the JDK may find it.",
                        file,
                        at,
                        at);
            }
        }
        return null;
    }

    /** What finds the member when it has this name, by a convention that depends on its class; or null. */
    public static String roleOfName(Element member, String name) {
        if ("createUI".equals(name) && isStaticWithParameter(member, "javax.swing.JComponent")) {
            return "Swing calls a static method named 'createUI' of the class of a look and feel.";
        }
        if ("from".equals(name) && isStaticWithParameter(member, "javax.management.openmbean.CompositeData")) {
            return "JMX calls a static method named 'from' to make an object of the class for an MXBean.";
        }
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
        if (Stream.of(oldName, newName).anyMatch(name -> isFoundAsABeanCompanion(sourceTypes, type, name))) {
            return "java.beans finds a class by the name of a bean, such as OrderBeanInfo or OrderEditor for Order.";
        }
        boolean isManagementInterface = type.getKind().isInterface()
                && Stream.of(oldName, newName).anyMatch(name -> name.endsWith("MBean") || name.endsWith("MXBean"));
        boolean hasManagementInterface = sourceTypes.supertypes(type).stream()
                .map(supertype -> supertype.getSimpleName().toString())
                .anyMatch(name -> name.equals(oldName + "MBean") || name.equals(newName + "MBean"));
        return isManagementInterface || hasManagementInterface
                ? "JMX finds the interface of a managed class by the names of both, such as HelloMBean for Hello."
                : null;
    }

    /** Whether the type would be one that java.beans looks up for a bean, or be a bean that has one, with this name. */
    private static boolean isFoundAsABeanCompanion(SourceTypes sourceTypes, TypeElement type, String name) {
        return BEAN_COMPANIONS.entrySet().stream().anyMatch(companion -> {
            boolean isOne = name.endsWith(companion.getKey()) && inherits(sourceTypes, type, companion.getValue());
            return isOne
                    || sourceTypes.all.stream()
                            .anyMatch(other -> other.getSimpleName().contentEquals(name + companion.getKey())
                                    && inherits(sourceTypes, other, companion.getValue()));
        });
    }

    private static boolean inherits(SourceTypes sourceTypes, TypeElement type, String supertypeName) {
        return sourceTypes.supertypes(type).stream()
                .anyMatch(supertype -> supertype.getQualifiedName().contentEquals(supertypeName));
    }

    private static boolean isStaticWithParameter(Element member, String type) {
        return member instanceof ExecutableElement method
                && Support.isStatic(method)
                && method.getParameters().size() == 1
                && type.equals(method.getParameters().getFirst().asType().toString());
    }

    /**
     * Whether the java launcher can start the type, or one nested in it, by its name: it has a main method, perhaps an
     * inherited one.
     */
    public static boolean canBeLaunched(Compilation compilation, TypeElement type) {
        return new SourceTypes(compilation)
                .all.stream()
                        .filter(launched -> isInOrIs(launched, type))
                        .filter(launched -> launched.getNestingKind() == NestingKind.TOP_LEVEL
                                || launched.getNestingKind() == NestingKind.MEMBER)
                        .flatMap(launched ->
                                ElementFilter.methodsIn(compilation.elements.getAllMembers(launched)).stream())
                        .anyMatch(method -> !method.getModifiers().contains(Modifier.PRIVATE)
                                && ENTRY_POINTS.contains(method.getSimpleName().toString())
                                && hasParametersOfAnEntryPoint(method));
    }

    private static boolean hasParametersOfAnEntryPoint(ExecutableElement method) {
        return method.getParameters().isEmpty()
                || method.getParameters().getFirst().asType().toString().startsWith("java.lang.String");
    }

    private static boolean isInOrIs(Element inner, Element outer) {
        for (Element e = inner; e != null; e = e.getEnclosingElement()) {
            if (e.equals(outer)) {
                return true;
            }
        }
        return false;
    }
}
