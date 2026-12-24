package io.github.riktigrefactor.java.analysis;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;

/**
 * A serializable class without a {@code serialVersionUID} gets one computed from its shape (Java Object Serialization
 * Specification 4.6). When an edit changes that shape, data serialized before the edit can no longer be read.
 */
public final class SerialVersion {
    private SerialVersion() {}

    /** The first class whose computed serialVersionUID the edits change, or null. */
    public static TypeElement changedBy(Compilation original, Compilation edited) {
        Map<String, Shape> after = shapes(edited);
        for (var entry : shapes(original).entrySet()) {
            Shape now = after.get(entry.getKey());
            if (now != null && !now.parts().equals(entry.getValue().parts())) {
                return entry.getValue().type();
            }
        }
        return null;
    }

    public static boolean isComputedFor(Compilation compilation, TypeElement type) {
        TypeElement serializable = compilation.elements.getTypeElement("java.io.Serializable");
        return (type.getKind() == ElementKind.CLASS)
                && compilation.types.isSubtype(
                        compilation.types.erasure(type.asType()), compilation.types.erasure(serializable.asType()))
                && type.getEnclosedElements().stream()
                        .noneMatch(member -> member.getKind() == ElementKind.FIELD
                                && member.getSimpleName().contentEquals("serialVersionUID"));
    }

    private record Shape(TypeElement type, Set<String> parts) {}

    private static Map<String, Shape> shapes(Compilation compilation) {
        Map<String, Shape> shapes = new TreeMap<>();
        for (TypeElement type : new SourceTypes(compilation).all) {
            if (isComputedFor(compilation, type)) {
                shapes.put(
                        compilation.elements.getBinaryName(type).toString(),
                        new Shape(type, partsOf(compilation, type)));
            }
        }
        return shapes;
    }

    private static Set<String> partsOf(Compilation compilation, TypeElement type) {
        Set<String> parts = new TreeSet<>();
        parts.add("class " + type.getModifiers());
        for (TypeMirror implemented : type.getInterfaces()) {
            parts.add("implements " + compilation.types.erasure(implemented));
        }
        for (Element member : type.getEnclosedElements()) {
            Set<Modifier> modifiers = member.getModifiers();
            boolean isPrivate = modifiers.contains(Modifier.PRIVATE);
            if (member.getKind() == ElementKind.STATIC_INIT) {
                parts.add("static initializer");
            } else if (member instanceof VariableElement field) {
                if (modifiers.contains(Modifier.STATIC) && field.getConstantValue() == null) {
                    parts.add("static initializer");
                }
                if (!isPrivate || !modifiers.contains(Modifier.STATIC) && !modifiers.contains(Modifier.TRANSIENT)) {
                    parts.add("field " + field.getSimpleName() + " " + modifiers + " "
                            + compilation.types.erasure(field.asType()));
                }
            } else if (member instanceof ExecutableElement method && !isPrivate) {
                StringBuilder part = new StringBuilder("method " + method.getSimpleName() + " " + modifiers + " (");
                method.getParameters()
                        .forEach(parameter -> part.append(compilation.types.erasure(parameter.asType()))
                                .append(','));
                parts.add(part.append(") ")
                        .append(compilation.types.erasure(method.getReturnType()))
                        .toString());
            }
        }
        return parts;
    }
}
