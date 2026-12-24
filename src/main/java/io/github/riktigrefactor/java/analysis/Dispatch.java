package io.github.riktigrefactor.java.analysis;

import io.github.riktigrefactor.java.RefusalCodes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.util.ElementFilter;

/**
 * Which method the virtual machine finds, where the compiler's own rules tell something else or nothing: no name in the
 * code shows these, so the re-binding check does not see an edit change them.
 */
final class Dispatch {
    private final Compilation compilation;
    private final Bindings bindings;
    private final SourceTypes sourceTypes;

    private Dispatch(Compilation compilation, Map<String, List<TextEdit>> editsByFile) {
        this.compilation = compilation;
        this.bindings = Bindings.of(compilation, editsByFile);
        this.sourceTypes = new SourceTypes(compilation);
    }

    /** A change that is not wanted: its refusal code, and what it is. */
    record Change(String refusalCode, String description) {}

    /** What the edits would change, or null. */
    static Change change(Compilation original, Compilation edited, Map<String, List<TextEdit>> editsByFile) {
        Dispatch before = new Dispatch(original, Map.of());
        Dispatch after = new Dispatch(edited, editsByFile);
        if (before.methods().equals(after.methods())) {
            return null;
        }
        Map<String, String> accessorsAfter = after.accessors();
        for (var accessor : before.accessors().entrySet()) {
            String now = accessorsAfter.get(accessor.getKey());
            if (now != null && !now.equals(accessor.getValue())) {
                return new Change(
                        RefusalCodes.RECORD_COMPONENT,
                        "a component of a record would have another accessor method, which record patterns call"
                                + " without naming it");
            }
        }
        String hidden = firstNew(before.hiddenInterfaceMethods(), after.hiddenInterfaceMethods());
        if (hidden != null) {
            return new Change(RefusalCodes.NAME_IN_HIERARCHY, hidden);
        }
        String overriding = firstNew(before.overridingInOnePackage(), after.overridingInOnePackage());
        return overriding == null ? null : new Change(RefusalCodes.OVERRIDING_WOULD_CHANGE, overriding);
    }

    private static String firstNew(Map<String, String> before, Map<String, String> after) {
        return after.entrySet().stream()
                .filter(fact -> !before.containsKey(fact.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    /** Every method declaration with its class: when edits leave these alone, they change nothing here. */
    private Set<String> methods() {
        Set<String> methods = new HashSet<>();
        for (TypeElement type : sourceTypes.all) {
            for (ExecutableElement method : methodsOf(type)) {
                methods.add(compilation.elements.getBinaryName(type) + " " + method.getModifiers() + " "
                        + descriptor(method));
            }
        }
        return methods;
    }

    /** The accessor of every record component. */
    private Map<String, String> accessors() {
        Map<String, String> accessors = new HashMap<>();
        for (TypeElement type : sourceTypes.all) {
            for (RecordComponentElement component : type.getRecordComponents()) {
                ExecutableElement accessor = component.getAccessor();
                boolean isWritten = compilation.trees.getPath(accessor) != null;
                accessors.put(
                        bindings.elementKey(type) + "#" + component.getSimpleName(),
                        isWritten ? bindings.elementKey(accessor) : "implicit");
            }
        }
        return accessors;
    }

    /**
     * The virtual machine looks a method up in the superclasses of a class before its interfaces, and stops at a
     * method that the class does not inherit: a private one, or a package-private one of another package. A call of an
     * interface method on the class then runs that one or fails, though the compiler chose the interface's method.
     */
    private Map<String, String> hiddenInterfaceMethods() {
        Map<String, String> hidden = new LinkedHashMap<>();
        for (TypeElement type : sourceTypes.all) {
            if (type.getKind().isInterface()) {
                continue;
            }
            for (TypeElement supertype : sourceTypes.supertypes(type)) {
                if (!supertype.getKind().isInterface()) {
                    continue;
                }
                for (ExecutableElement method : methodsOf(supertype)) {
                    ExecutableElement found = Support.isStatic(method) || isPrivate(method)
                            ? null
                            : notInheritedMethodFoundFirst(type, method);
                    if (found != null) {
                        hidden.put(
                                String.join(
                                        "|",
                                        bindings.elementKey(type),
                                        bindings.elementKey(method),
                                        bindings.elementKey(found)),
                                "the virtual machine would find '"
                                        + found.getEnclosingElement().getSimpleName() + "."
                                        + found + "', which '" + nameOf(type) + "' does not inherit, before '"
                                        + supertype.getSimpleName() + "." + method + "'");
                    }
                }
            }
        }
        return hidden;
    }

    private ExecutableElement notInheritedMethodFoundFirst(TypeElement type, ExecutableElement interfaceMethod) {
        String descriptor = descriptor(interfaceMethod);
        for (TypeElement declaring = type; declaring != null; declaring = superclassOf(declaring)) {
            for (ExecutableElement method : SourceTypes.methodsNamed(declaring, interfaceMethod.getSimpleName())) {
                if (compilation.elements.overrides(method, interfaceMethod, type)) {
                    return null;
                }
                if (descriptor(method).equals(descriptor)) {
                    boolean isInherited = !isPrivate(method)
                            && (!isPackagePrivate(method)
                                    || Support.packageOf(method).equals(Support.packageOf(type)));
                    return declaring.equals(type) || isInherited ? null : method;
                }
            }
        }
        return null;
    }

    /**
     * A method overrides a package-private one of a superclass in its package, also when a class of another package,
     * which does not inherit that one, is between them.
     */
    private Map<String, String> overridingInOnePackage() {
        Map<String, String> overriding = new LinkedHashMap<>();
        for (TypeElement type : sourceTypes.all) {
            for (ExecutableElement method : methodsOf(type)) {
                for (TypeElement above = superclassOf(type); above != null; above = superclassOf(above)) {
                    for (ExecutableElement overridden : SourceTypes.methodsNamed(above, method.getSimpleName())) {
                        if (overridesInOnePackage(compilation, method, overridden)) {
                            overriding.put(
                                    bindings.elementKey(method) + "|" + bindings.elementKey(overridden),
                                    "'" + nameOf(type) + "." + method + "' would override '" + above.getSimpleName()
                                            + "." + overridden + "'");
                        }
                    }
                }
            }
        }
        return overriding;
    }

    /** Whether the rule of {@link #overridingInOnePackage()} makes one method override the other. */
    static boolean overridesInOnePackage(
            Compilation compilation, ExecutableElement method, ExecutableElement overridden) {
        return isPackagePrivate(overridden)
                && !Support.isStatic(overridden)
                && !Support.isStatic(method)
                && !isPrivate(method)
                && !method.equals(overridden)
                && Support.packageOf(method).equals(Support.packageOf(overridden))
                && descriptor(compilation, method).equals(descriptor(compilation, overridden))
                && compilation.types.isSubtype(
                        compilation.types.erasure(method.getEnclosingElement().asType()),
                        compilation.types.erasure(
                                overridden.getEnclosingElement().asType()));
    }

    private static List<ExecutableElement> methodsOf(TypeElement type) {
        return ElementFilter.methodsIn(type.getEnclosedElements());
    }

    private static boolean isPrivate(Element element) {
        return element.getModifiers().contains(Modifier.PRIVATE);
    }

    private static boolean isPackagePrivate(Element element) {
        Set<Modifier> modifiers = element.getModifiers();
        return !modifiers.contains(Modifier.PUBLIC)
                && !modifiers.contains(Modifier.PROTECTED)
                && !modifiers.contains(Modifier.PRIVATE);
    }

    private static TypeElement superclassOf(TypeElement type) {
        return type.getSuperclass() instanceof DeclaredType declared ? (TypeElement) declared.asElement() : null;
    }

    private static String nameOf(TypeElement type) {
        return type.getSimpleName().isEmpty()
                ? "an anonymous class"
                : type.getSimpleName().toString();
    }

    private String descriptor(ExecutableElement method) {
        return descriptor(compilation, method);
    }

    /** The name and erased types by which the virtual machine finds a method. */
    private static String descriptor(Compilation compilation, ExecutableElement method) {
        return method.getParameters().stream()
                .map(parameter -> compilation.types.erasure(parameter.asType()).toString())
                .collect(Collectors.joining(
                        ",", method.getSimpleName() + "(", ")" + compilation.types.erasure(method.getReturnType())));
    }
}
