package io.github.riktigrefactor.java.analysis;

import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;

/**
 * The warnings for declarations that are renamed, removed, moved, or given another signature, and that code outside the
 * workspace could be using (correctness-and-refusal-principles.md#visible-outside-the-workspace).
 */
public final class OutsideVisibility {
    private OutsideVisibility() {}

    /**
     * One warning for each declaration that outside code could use, and one for each that a framework could.
     *
     * @param whatOutsideCodeSees completes the sentence "Code outside the workspace could be using x, ...".
     */
    public static List<Warning> warnings(
            Compilation compilation, Collection<? extends Element> declarations, String whatOutsideCodeSees) {
        return warnings(compilation, declarations, whatOutsideCodeSees, false);
    }

    /** The same for declarations that get another name, and stay what they are otherwise. */
    public static List<Warning> warningsOfRename(
            Compilation compilation, Collection<? extends Element> declarations, String newName) {
        return warnings(compilation, declarations, "which is now named '" + newName + "'.", true);
    }

    private static List<Warning> warnings(
            Compilation compilation,
            Collection<? extends Element> declarations,
            String whatOutsideCodeSees,
            boolean isRenamed) {
        List<Warning> warnings = new ArrayList<>();
        for (Element declaration : declarations) {
            var path = compilation.pathTo(declaration);
            if (path == null) {
                continue;
            }
            var unit = path.getCompilationUnit();
            String annotation = Libraries.annotationThatCanFind(compilation, declaration, isRenamed);
            if (annotation != null) {
                warnings.add(new Warning(
                        WarningCodes.FRAMEWORK_MAY_USE,
                        "The framework that reads the annotation @" + annotation + " could be using '"
                                + declaration.getSimpleName() + "', " + whatOutsideCodeSees,
                        compilation.fileOfUnit.get(unit),
                        (int) compilation.start(unit, path.getLeaf()),
                        (int) compilation.end(unit, path.getLeaf())));
            }
            if (!isVisible(compilation, declaration)) {
                continue;
            }
            warnings.add(new Warning(
                    WarningCodes.VISIBLE_OUTSIDE_WORKSPACE,
                    "Code outside the workspace could be using '" + declaration.getSimpleName() + "', "
                            + whatOutsideCodeSees,
                    compilation.fileOfUnit.get(unit),
                    (int) compilation.start(unit, path.getLeaf()),
                    (int) compilation.end(unit, path.getLeaf())));
        }
        return warnings;
    }

    private static boolean isVisible(Compilation compilation, Element declaration) {
        if (canBeUsedFromItsPackage(declaration)
                && compilation.program.isPackageAlsoOutside(compilation
                        .elements
                        .getPackageOf(declaration)
                        .getQualifiedName()
                        .toString())) {
            return true;
        }
        Element current = declaration;
        while (!(current instanceof PackageElement)) {
            boolean isType = current instanceof TypeElement;
            if (current == null || isType && ((TypeElement) current).getNestingKind() == NestingKind.LOCAL) {
                return false;
            }
            if (!current.getModifiers().contains(Modifier.PUBLIC)
                    && !current.getModifiers().contains(Modifier.PROTECTED)) {
                // A public subclass hands the public members of a hidden class to outside code.
                return current != declaration
                        && isInheritedByAPublicType(compilation, (TypeElement) current)
                        && isExported(compilation, declaration);
            }
            current = current.getEnclosingElement();
        }
        return isExported(compilation, declaration);
    }

    /** Whether it is a type or a member, and neither it nor anything around it is private or local. */
    private static boolean canBeUsedFromItsPackage(Element declaration) {
        ElementKind kind = declaration.getKind();
        if (!(kind.isDeclaredType()
                || kind.isField()
                || kind == ElementKind.METHOD
                || kind == ElementKind.CONSTRUCTOR)) {
            return false;
        }
        for (Element current = declaration;
                !(current instanceof PackageElement);
                current = current.getEnclosingElement()) {
            if (current == null || current.getModifiers().contains(Modifier.PRIVATE)) {
                return false;
            }
            if (current instanceof TypeElement type
                    && type.getNestingKind() != NestingKind.TOP_LEVEL
                    && type.getNestingKind() != NestingKind.MEMBER) {
                return false;
            }
        }
        return true;
    }

    private static boolean isInheritedByAPublicType(Compilation compilation, TypeElement hidden) {
        SourceTypes sourceTypes = new SourceTypes(compilation);
        return sourceTypes.all.stream()
                .anyMatch(type -> type.getKind() != ElementKind.ANNOTATION_TYPE
                        && type.getModifiers().contains(Modifier.PUBLIC)
                        && sourceTypes.supertypes(type).contains(hidden));
    }

    private static boolean isExported(Compilation compilation, Element declaration) {
        ModuleElement module = compilation.elements.getModuleOf(declaration);
        if (module == null || module.isUnnamed()) {
            return true;
        }
        PackageElement declarationPackage = compilation.elements.getPackageOf(declaration);
        return module.getDirectives().stream()
                .anyMatch(directive -> directive instanceof ModuleElement.ExportsDirective exports
                        && exports.getPackage().equals(declarationPackage));
    }
}
