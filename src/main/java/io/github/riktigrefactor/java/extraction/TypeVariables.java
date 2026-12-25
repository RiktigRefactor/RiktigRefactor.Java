package io.github.riktigrefactor.java.extraction;

import io.github.riktigrefactor.java.analysis.TypeText;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/** The type variables that a new declaration must declare as its own because its signature mentions them. */
public final class TypeVariables {
    private TypeVariables() {}

    /** The declaration of the type variables the types mention, with their bounds, such as {@code <T extends Number>}; empty when they mention none. */
    public static String declaration(List<TypeMirror> types) {
        return declarationOf(mentionedIn(types), TypeText::qualified);
    }

    /** The declaration of the given type variables, with their bounds written by {@code typeText}; empty when there are none. */
    public static String declarationOf(List<TypeVariable> variables, Function<TypeMirror, String> typeText) {
        if (variables.isEmpty()) {
            return "";
        }
        return variables.stream()
                .map(v -> {
                    TypeMirror bound = v.getUpperBound();
                    String bounds = bound instanceof IntersectionType intersection
                            ? intersection.getBounds().stream().map(typeText).collect(Collectors.joining(" & "))
                            : typeText.apply(bound);
                    return "java.lang.Object".equals(bound.toString()) ? nameOf(v) : nameOf(v) + " extends " + bounds;
                })
                .collect(Collectors.joining(", ", "<", ">"));
    }

    /** Without the annotations that a use of it can have. */
    public static String nameOf(TypeVariable variable) {
        return variable.asElement().getSimpleName().toString();
    }

    /** The type variables the types mention, and those their bounds mention, in order of first mention. */
    public static List<TypeVariable> mentionedIn(List<TypeMirror> types) {
        Set<String> seen = new LinkedHashSet<>();
        List<TypeVariable> result = new ArrayList<>();
        for (TypeMirror type : types) {
            collectTypeVariables(type, seen, result);
        }
        return result;
    }

    private static void collectTypeVariables(TypeMirror type, Set<String> seen, List<TypeVariable> into) {
        switch (type) {
            case null -> {}
            case TypeVariable variable -> {
                if (seen.add(nameOf(variable))) {
                    into.add(variable);
                    collectTypeVariables(variable.getUpperBound(), seen, into);
                }
            }
            case IntersectionType intersection ->
                intersection.getBounds().forEach(b -> collectTypeVariables(b, seen, into));
            case ArrayType array -> collectTypeVariables(array.getComponentType(), seen, into);
            case DeclaredType declared -> {
                declared.getTypeArguments().forEach(a -> collectTypeVariables(a, seen, into));
                if (declared.getEnclosingType().getKind() != TypeKind.NONE) {
                    collectTypeVariables(declared.getEnclosingType(), seen, into);
                }
            }
            case WildcardType wildcard -> {
                collectTypeVariables(wildcard.getExtendsBound(), seen, into);
                collectTypeVariables(wildcard.getSuperBound(), seen, into);
            }
            default -> {}
        }
    }
}
