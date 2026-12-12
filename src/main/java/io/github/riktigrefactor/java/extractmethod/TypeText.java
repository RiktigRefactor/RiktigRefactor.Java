package io.github.riktigrefactor.java.extractmethod;

import java.util.stream.Collectors;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;

/** Writes a type as source text, either with every class fully qualified or with the package left out. */
final class TypeText {
    private TypeText() {}

    /**
     * The type with the package of every class left out, such as {@code List<String>} and {@code Map.Entry<K, V>}.
     * Whether those names mean the same classes where the text is put is for the caller to check.
     */
    static String withoutPackages(TypeMirror type) {
        if (!type.getAnnotationMirrors().isEmpty()) {
            return type.toString();
        }
        return switch (type) {
            case ArrayType array -> withoutPackages(array.getComponentType()) + "[]";
            case DeclaredType declared -> {
                TypeElement element = (TypeElement) declared.asElement();
                String name = declared.getEnclosingType().getKind() == TypeKind.DECLARED
                        ? withoutPackages(declared.getEnclosingType()) + "." + element.getSimpleName()
                        : nameWithoutPackage(element);
                yield declared.getTypeArguments().isEmpty()
                        ? name
                        : name
                                + declared.getTypeArguments().stream()
                                        .map(TypeText::withoutPackages)
                                        .collect(Collectors.joining(", ", "<", ">"));
            }
            case WildcardType wildcard -> {
                if (wildcard.getExtendsBound() != null) {
                    yield "? extends " + withoutPackages(wildcard.getExtendsBound());
                }
                yield wildcard.getSuperBound() != null ? "? super " + withoutPackages(wildcard.getSuperBound()) : "?";
            }
            default -> type.toString();
        };
    }

    private static String nameWithoutPackage(TypeElement element) {
        return element.getEnclosingElement() instanceof TypeElement outer
                ? nameWithoutPackage(outer) + "." + element.getSimpleName()
                : element.getSimpleName().toString();
    }
}
