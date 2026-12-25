package io.github.riktigrefactor.java.extraction;

import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Libraries;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;

/**
 * The type annotations, such as in {@code List<@NonNull String>}, that a new signature repeats. The compiler only
 * records them, so they do not change what the code does.
 */
public final class TypeAnnotations {
    private TypeAnnotations() {}

    /** One of the platform, whose meaning the tool does not know, or null. */
    public static Element ofThePlatform(Compilation compilation, List<TypeMirror> types) {
        return in(types).stream()
                .filter(annotation -> Libraries.isOfThePlatform(compilation, annotation))
                .findFirst()
                .orElse(null);
    }

    /**
     * A warning for each that a framework could read.
     *
     * @param newDeclaration such as "the new method"
     */
    public static List<Warning> warnings(
            Compilation compilation, List<TypeMirror> types, String newDeclaration, String file, Selection selection) {
        List<Warning> warnings = new ArrayList<>();
        for (Element annotation : in(types)) {
            if (Libraries.isForAFramework(compilation, annotation)) {
                warnings.add(new Warning(
                        WarningCodes.FRAMEWORK_MAY_USE,
                        "The signature of " + newDeclaration + " repeats the annotation @" + annotation.getSimpleName()
                                + " of a type, and a framework that reads it could act on it there too.",
                        file,
                        selection.start(),
                        selection.end()));
            }
        }
        return warnings;
    }

    private static Set<Element> in(List<TypeMirror> types) {
        Set<Element> annotations = new LinkedHashSet<>();
        types.forEach(type -> collect(type, annotations));
        return annotations;
    }

    private static void collect(TypeMirror type, Set<Element> into) {
        if (type == null) {
            return;
        }
        for (AnnotationMirror annotation : type.getAnnotationMirrors()) {
            into.add(annotation.getAnnotationType().asElement());
        }
        switch (type) {
            case ArrayType array -> collect(array.getComponentType(), into);
            case DeclaredType declared -> {
                declared.getTypeArguments().forEach(argument -> collect(argument, into));
                collect(declared.getEnclosingType(), into);
            }
            case WildcardType wildcard -> {
                collect(wildcard.getExtendsBound(), into);
                collect(wildcard.getSuperBound(), into);
            }
            case IntersectionType intersection -> intersection.getBounds().forEach(bound -> collect(bound, into));
            default -> {}
        }
    }
}
