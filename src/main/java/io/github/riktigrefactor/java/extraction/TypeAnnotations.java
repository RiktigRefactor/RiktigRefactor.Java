package io.github.riktigrefactor.java.extraction;

import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;

/** Finds type annotations, such as in {@code List<@NonNull String>}. */
public final class TypeAnnotations {
    private TypeAnnotations() {}

    public static boolean isIn(TypeMirror type) {
        if (type == null) {
            return false;
        }
        if (!type.getAnnotationMirrors().isEmpty()) {
            return true;
        }
        return switch (type) {
            case ArrayType array -> isIn(array.getComponentType());
            case DeclaredType declared ->
                declared.getTypeArguments().stream().anyMatch(TypeAnnotations::isIn)
                        || isIn(declared.getEnclosingType());
            case WildcardType wildcard ->
                isIn(wildcard.getExtendsBound()) || isIn(wildcard.getSuperBound());
            case IntersectionType intersection ->
                intersection.getBounds().stream().anyMatch(TypeAnnotations::isIn);
            default -> false;
        };
    }
}
