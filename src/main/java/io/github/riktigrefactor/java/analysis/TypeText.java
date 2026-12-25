package io.github.riktigrefactor.java.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/** Writes a type as source text, with its annotations. */
public final class TypeText {
    private final Function<TypeElement, String> nameOf;

    private final boolean writesAnnotations;

    private TypeText(Function<TypeElement, String> nameOf, boolean writesAnnotations) {
        this.nameOf = nameOf;
        this.writesAnnotations = writesAnnotations;
    }

    /** The type with each class written as {@code nameOf} gives it. */
    static String with(TypeMirror type, Function<TypeElement, String> nameOf) {
        return new TypeText(nameOf, true).write(type);
    }

    /** The type as the compiler writes it, but for its annotations, which mean nothing to the compiler. */
    static String withoutAnnotations(TypeMirror type) {
        String text = type.toString();
        return text.indexOf('@') < 0
                ? text
                : new TypeText(element -> element.getQualifiedName().toString(), false)
                        .write(type)
                        .replace(", ", ",");
    }

    /** The type with every class fully qualified. */
    public static String qualified(TypeMirror type) {
        return with(type, element -> element.getQualifiedName().toString());
    }

    /**
     * The type with the package of every class left out, such as {@code List<String>} and {@code Map.Entry<K, V>}.
     * Whether those names mean the same classes where the text is put is for the caller to check.
     */
    public static String withoutPackages(TypeMirror type) {
        return with(type, TypeText::nameWithoutPackage);
    }

    private static String nameWithoutPackage(TypeElement element) {
        return element.getEnclosingElement() instanceof TypeElement outer
                ? nameWithoutPackage(outer) + "." + element.getSimpleName()
                : element.getSimpleName().toString();
    }

    private String write(TypeMirror type) {
        return switch (type) {
            case ArrayType array -> writeArray(array);
            case DeclaredType declared -> writeDeclared(declared);
            case WildcardType wildcard -> {
                String bound = wildcard.getExtendsBound() != null
                        ? " extends " + write(wildcard.getExtendsBound())
                        : wildcard.getSuperBound() != null ? " super " + write(wildcard.getSuperBound()) : "";
                yield annotationsOf(type) + "?" + bound;
            }
            case TypeVariable variable -> annotationsOf(type) + variable.asElement();
            default ->
                type.getKind().isPrimitive()
                        ? annotationsOf(type) + type.getKind().name().toLowerCase(java.util.Locale.ROOT)
                        : type.toString();
        };
    }

    /** In {@code String @A [] @B []}, the outer array comes first. */
    private String writeArray(ArrayType array) {
        StringBuilder dimensions = new StringBuilder();
        TypeMirror component = array;
        while (component instanceof ArrayType dimension) {
            String annotations = annotationsOf(dimension).strip();
            dimensions
                    .append(annotations.isEmpty() ? "" : " " + annotations + " ")
                    .append("[]");
            component = dimension.getComponentType();
        }
        return write(component) + dimensions;
    }

    private String writeDeclared(DeclaredType declared) {
        TypeElement element = (TypeElement) declared.asElement();
        boolean isInAGenericType = declared.getEnclosingType() instanceof DeclaredType outer
                && outer.getKind() == TypeKind.DECLARED
                && !(outer.getTypeArguments().isEmpty()
                        && outer.getAnnotationMirrors().isEmpty());
        String name = isInAGenericType
                ? write(declared.getEnclosingType()) + "." + element.getSimpleName()
                : nameOf.apply(element);
        // The annotations of a type are written before the last part of its name.
        int lastPart = name.lastIndexOf('.') + 1;
        String arguments = declared.getTypeArguments().isEmpty()
                ? ""
                : declared.getTypeArguments().stream().map(this::write).collect(Collectors.joining(", ", "<", ">"));
        return name.substring(0, lastPart) + annotationsOf(declared) + name.substring(lastPart) + arguments;
    }

    private String annotationsOf(TypeMirror type) {
        if (!writesAnnotations) {
            return "";
        }
        return type.getAnnotationMirrors().stream()
                .map(annotation -> write(annotation) + " ")
                .collect(Collectors.joining());
    }

    private String write(AnnotationMirror annotation) {
        List<String> values = new ArrayList<>();
        annotation
                .getElementValues()
                .forEach((element, value) -> values.add(element.getSimpleName() + " = " + write(value)));
        return "@" + nameOf.apply((TypeElement) annotation.getAnnotationType().asElement())
                + (values.isEmpty() ? "" : "(" + String.join(", ", values) + ")");
    }

    private String write(AnnotationValue value) {
        return switch (value.getValue()) {
            case VariableElement constant ->
                nameOf.apply((TypeElement) constant.getEnclosingElement()) + "." + constant.getSimpleName();
            case TypeMirror type -> write(type) + ".class";
            case AnnotationMirror annotation -> write(annotation);
            case List<?> values ->
                values.stream().map(each -> write((AnnotationValue) each)).collect(Collectors.joining(", ", "{", "}"));
            default -> value.toString();
        };
    }
}
