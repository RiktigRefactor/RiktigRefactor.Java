package io.github.riktigrefactor.java.analysis;

import com.sun.source.util.TreePath;
import java.lang.module.ModuleFinder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ModuleElement;

/**
 * Which declarations come from the JDK, and which from libraries. The names that a library or framework expects are not
 * accounted for (the specification's limitations.md).
 */
public final class Libraries {
    /** Annotations, by the start of their names, that only a compiler, an editor or a checking tool reads. */
    private static final List<String> READ_BY_CHECKING_TOOLS = List.of(
            "org.jspecify.annotations.",
            "org.jetbrains.annotations.",
            "org.checkerframework.",
            "org.eclipse.jdt.annotation.",
            "org.apiguardian.api.",
            "org.codehaus.mojo.animal_sniffer.",
            "com.google.errorprone.annotations.",
            "com.google.common.annotations.",
            "edu.umd.cs.findbugs.annotations.",
            "androidx.annotation.",
            "net.jcip.annotations.",
            "javax.annotation.concurrent.",
            "javax.annotation.Nonnull",
            "javax.annotation.Nullable",
            "javax.annotation.CheckForNull",
            "javax.annotation.CheckReturnValue",
            "javax.annotation.ParametersAreNonnullByDefault",
            "javax.annotation.ParametersAreNullableByDefault",
            "javax.annotation.OverridingMethodsMustInvokeSuper",
            "jakarta.annotation.Nonnull",
            "jakarta.annotation.Nullable");

    private static final Set<String> MODULES_OF_THE_PLATFORM = platformModules();

    private Libraries() {}

    private static Set<String> platformModules() {
        Set<String> names = new HashSet<>();
        ModuleFinder.ofSystem()
                .findAll()
                .forEach(module -> names.add(module.descriptor().name()));
        return names;
    }

    /** Whether the JDK declares the element, whose code is known not to depend on the workspace's names. */
    public static boolean isOfThePlatform(Compilation compilation, Element element) {
        ModuleElement module = compilation.elements.getModuleOf(element);
        return module == null || module.isUnnamed()
                ? Support.packageOf(element).startsWith("java.")
                : MODULES_OF_THE_PLATFORM.contains(module.getQualifiedName().toString());
    }

    static boolean isOfALibrary(Compilation compilation, Element element) {
        TreePath path = compilation.pathTo(element);
        boolean isInSource = path != null && compilation.fileOfUnit.containsKey(path.getCompilationUnit());
        return !isInSource && !isOfThePlatform(compilation, element);
    }

    public static boolean isReadByCheckingToolsAlone(String annotation) {
        return READ_BY_CHECKING_TOOLS.stream().anyMatch(annotation::startsWith);
    }

    /** Whether something other than the compiler, the JDK and checking tools could read the annotation. */
    public static boolean isForAFramework(Compilation compilation, Element annotation) {
        return !isOfThePlatform(compilation, annotation) && !isReadByCheckingToolsAlone(annotation.toString());
    }

    /** The simple name of an annotation of a library, by which a framework could find the declaration, or null. */
    static String annotationThatCanFind(Compilation compilation, Element declaration, boolean isRenamed) {
        for (AnnotationMirror annotation : declaration.getAnnotationMirrors()) {
            Element type = annotation.getAnnotationType().asElement();
            // JUnit finds a test by its annotation, whatever its name is.
            if (isOfALibrary(compilation, type)
                    && !isReadByCheckingToolsAlone(type.toString())
                    && !(isRenamed && type.toString().startsWith("org.junit."))) {
                return type.getSimpleName().toString();
            }
        }
        return null;
    }
}
