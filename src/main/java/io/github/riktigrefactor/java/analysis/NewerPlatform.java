package io.github.riktigrefactor.java.analysis;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;

/**
 * Code that is compiled for an older Java runs on a newer one too, whose classes have more methods. The compiler does
 * not know those, but the virtual machine makes a method of the program override them, such as List.getFirst.
 */
public final class NewerPlatform {
    private NewerPlatform() {}

    /** A method of the JDK that runs the tool, which one of the methods overrides if it has this name; or null. */
    public static String methodOverriddenBy(
            Compilation compilation, Collection<? extends Element> methods, String name) {
        SourceTypes sourceTypes = new SourceTypes(compilation);
        for (Element element : methods) {
            if (element.getKind() != ElementKind.METHOD
                    || Support.isStatic(element)
                    || element.getModifiers().contains(javax.lang.model.element.Modifier.PRIVATE)) {
                continue;
            }
            ExecutableElement method = (ExecutableElement) element;
            for (TypeElement type : sourceTypes.all) {
                if (!sourceTypes.isMemberOf(method, type)) {
                    continue;
                }
                for (TypeElement supertype : sourceTypes.supertypes(type)) {
                    if (!sourceTypes.isInSource(supertype)
                            && Libraries.isOfThePlatform(compilation, supertype)
                            && methodsNow(compilation, supertype)
                                    .anyMatch(now -> now.getName().equals(name)
                                            && hasSameDescriptor(compilation, method, now))) {
                        return supertype.getQualifiedName() + "." + name;
                    }
                }
            }
        }
        return null;
    }

    private static Stream<Method> methodsNow(Compilation compilation, TypeElement type) {
        try {
            String name = compilation.elements.getBinaryName(type).toString();
            return Arrays.stream(Class.forName(name, false, ClassLoader.getPlatformClassLoader())
                            .getDeclaredMethods())
                    .filter(method -> !Modifier.isStatic(method.getModifiers())
                            && (Modifier.isPublic(method.getModifiers())
                                    || Modifier.isProtected(method.getModifiers())));
        } catch (ClassNotFoundException | LinkageError e) {
            // This JDK does not have the type any more, so it says nothing about its methods.
            return Stream.empty();
        }
    }

    private static boolean hasSameDescriptor(Compilation compilation, ExecutableElement method, Method now) {
        List<String> parameters = method.getParameters().stream()
                .map(parameter -> erased(compilation, parameter.asType()))
                .toList();
        List<String> parametersNow = Arrays.stream(now.getParameterTypes())
                .map(Class::getCanonicalName)
                .toList();
        return parameters.equals(parametersNow)
                && erased(compilation, method.getReturnType())
                        .equals(now.getReturnType().getCanonicalName());
    }

    private static String erased(Compilation compilation, TypeMirror type) {
        return compilation.types.erasure(type).toString();
    }
}
