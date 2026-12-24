package io.github.riktigrefactor.java.analysis;

import com.sun.source.util.TreePath;
import java.lang.module.ModuleFinder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.TypeElement;

/**
 * What libraries that are on the class path can find out about the workspace's code at run time, without code that
 * names it: a framework by its annotations, and a library that maps objects to data by their fields and accessors.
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

    /** Annotations of classes that a framework creates and calls, but does not map to data. */
    private static final Set<String> MARK_A_CLASS_WITHOUT_DATA = Set.of(
            "org.springframework.stereotype.Component",
            "org.springframework.stereotype.Controller",
            "org.springframework.stereotype.Repository",
            "org.springframework.stereotype.Service",
            "org.springframework.web.bind.annotation.RestController",
            "org.springframework.context.annotation.Configuration",
            "org.springframework.boot.autoconfigure.SpringBootApplication");

    /** Classes of libraries that read or write objects, or look names in templates or queries up in them. */
    private static final List<String> MAPPERS = List.of(
            "com.fasterxml.jackson.databind.ObjectMapper",
            "tools.jackson.databind.ObjectMapper",
            "com.google.gson.Gson",
            "com.squareup.moshi.Moshi",
            "org.yaml.snakeyaml.Yaml",
            "com.thoughtworks.xstream.XStream",
            "com.esotericsoftware.kryo.Kryo",
            "org.apache.avro.reflect.ReflectData",
            "org.apache.commons.beanutils.BeanUtils",
            "org.apache.commons.beanutils2.BeanUtils",
            "org.modelmapper.ModelMapper",
            "org.dozer.Mapper",
            "com.github.dozermapper.core.Mapper",
            "org.springframework.beans.BeanUtils",
            "org.springframework.expression.ExpressionParser",
            "org.apache.ibatis.session.SqlSession",
            "org.hibernate.Session",
            "javax.persistence.EntityManager",
            "jakarta.persistence.EntityManager",
            "javax.xml.bind.JAXBContext",
            "jakarta.xml.bind.JAXBContext",
            "javax.json.bind.Jsonb",
            "jakarta.json.bind.Jsonb",
            "org.apache.johnzon.mapper.Mapper",
            "com.alibaba.fastjson.JSON",
            "com.alibaba.fastjson2.JSON",
            "org.bson.codecs.pojo.PojoCodecProvider",
            "org.simpleframework.xml.core.Persister",
            "com.opencsv.CSVReader",
            "freemarker.template.Configuration",
            "org.thymeleaf.TemplateEngine",
            "org.apache.velocity.app.VelocityEngine",
            "com.github.mustachejava.MustacheFactory",
            "com.samskivert.mustache.Mustache",
            "com.github.jknack.handlebars.Handlebars",
            "javax.el.ExpressionFactory",
            "jakarta.el.ExpressionFactory",
            "ognl.Ognl",
            "org.mvel2.MVEL",
            "org.apache.commons.jexl3.JexlEngine");

    private static final Pattern ACCESSOR_THAT_READS = Pattern.compile("(?:get|is|has)\\p{Lu}.*");
    private static final Pattern ACCESSOR_THAT_WRITES = Pattern.compile("(?:set|with|add)\\p{Lu}.*");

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
    static boolean isOfThePlatform(Compilation compilation, Element element) {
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

    /** What a library may do by the name of the declaration, now or when it has the new name, or null. */
    public static String use(Compilation compilation, Element declaration, String newName) {
        return switch (declaration.getKind()) {
            case FIELD, ENUM_CONSTANT, METHOD ->
                useOfMember(compilation, declaration, isData(declaration) || isInstanceAccessor(declaration, newName));
            case PARAMETER -> useOfParameter(compilation, declaration);
            case CLASS, INTERFACE, ENUM, RECORD, ANNOTATION_TYPE ->
                useByAnnotation(compilation, declaration, "Its name");
            default -> null;
        };
    }

    /** What a library may do with a member that is deleted, moved, or made static or an instance member, or null. */
    static String useWhenChanged(Compilation compilation, Element member) {
        boolean isData = isData(member)
                || !member.getModifiers().contains(Modifier.PRIVATE) && isAccessor(member, member.getSimpleName());
        return useOfMember(compilation, member, isData);
    }

    private static String useOfMember(Compilation compilation, Element member, boolean isData) {
        String byAnnotation = useByAnnotation(compilation, member, "It");
        if (byAnnotation != null) {
            return byAnnotation;
        }
        TypeElement owner = (TypeElement) member.getEnclosingElement();
        if (member instanceof ExecutableElement
                && owner.getKind().isInterface()
                && member.getModifiers().contains(Modifier.ABSTRACT)) {
            for (TypeElement supertype : new SourceTypes(compilation).supertypes(owner)) {
                if (isOfALibrary(compilation, supertype)) {
                    return "A library can implement '" + owner.getSimpleName() + "', which extends its interface '"
                            + supertype.getSimpleName() + "', by the names of the methods.";
                }
            }
        }
        if (!isData) {
            return null;
        }
        boolean isWithoutData = false;
        for (Element type = owner; type instanceof TypeElement; type = type.getEnclosingElement()) {
            for (AnnotationMirror annotation : type.getAnnotationMirrors()) {
                String name = nameOf(annotation);
                if (MARK_A_CLASS_WITHOUT_DATA.contains(name)) {
                    isWithoutData |= type.equals(owner);
                } else if (isMeaningfulToALibrary(compilation, annotation, new HashSet<>())) {
                    return "Its class is annotated with @" + simpleNameOf(annotation)
                            + ", by which a framework may map its fields and accessors by their names.";
                }
            }
        }
        if (isWithoutData && member.getKind() == ElementKind.FIELD) {
            return null;
        }
        for (String mapper : MAPPERS) {
            if (compilation.elements.getTypeElement(mapper) != null) {
                return "The code is compiled with " + mapper
                        + ", a library that maps the fields and accessors of objects by their names.";
            }
        }
        return null;
    }

    /** Whether the member is one that libraries take for a property of an object, or for a value of an enum. */
    private static boolean isData(Element member) {
        return switch (member.getKind()) {
            case ENUM_CONSTANT -> true;
            case FIELD -> !Support.isStatic(member);
            default -> isInstanceAccessor(member, member.getSimpleName());
        };
    }

    private static boolean isInstanceAccessor(Element member, CharSequence name) {
        return isAccessor(member, name)
                && !Support.isStatic(member)
                && !member.getModifiers().contains(Modifier.PRIVATE);
    }

    private static boolean isAccessor(Element member, CharSequence name) {
        if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD) {
            return false;
        }
        // A static one is given its object, and could become one without that parameter.
        int parameters = method.getParameters().size();
        int most = Support.isStatic(method) ? 1 : 0;
        return parameters <= most && ACCESSOR_THAT_READS.matcher(name).matches()
                || parameters <= most + 1 && ACCESSOR_THAT_WRITES.matcher(name).matches();
    }

    private static String useOfParameter(Compilation compilation, Element parameter) {
        String byAnnotation = useByAnnotation(compilation, parameter, "Its name");
        if (byAnnotation == null
                && parameter.getEnclosingElement() instanceof ExecutableElement method
                // Otherwise it is the parameter of a lambda in the method.
                && method.getParameters().contains(parameter)) {
            byAnnotation = useByAnnotation(compilation, method, "The name of its parameter");
            boolean keepsNames = compilation.program.settings().options().contains("-parameters");
            if (byAnnotation == null && keepsNames && method.getKind() == ElementKind.CONSTRUCTOR) {
                return "The build keeps the names of parameters (-parameters), by which a library may choose the"
                        + " arguments of a constructor.";
            }
        }
        return byAnnotation;
    }

    private static String useByAnnotation(Compilation compilation, Element declaration, String what) {
        for (AnnotationMirror annotation : declaration.getAnnotationMirrors()) {
            if (isMeaningfulToALibrary(compilation, annotation, new HashSet<>())) {
                return what + " can matter to the framework that reads the annotation @" + simpleNameOf(annotation)
                        + ".";
            }
        }
        return null;
    }

    /** Whether a library declares the annotation, or one that the annotation itself has. */
    private static boolean isMeaningfulToALibrary(
            Compilation compilation, AnnotationMirror annotation, Set<Element> visited) {
        Element type = annotation.getAnnotationType().asElement();
        if (!visited.add(type) || isReadByCheckingToolsAlone(type.toString()) || isOfThePlatform(compilation, type)) {
            return false;
        }
        return isOfALibrary(compilation, type)
                || type.getAnnotationMirrors().stream()
                        .anyMatch(meta -> isMeaningfulToALibrary(compilation, meta, visited));
    }

    private static String nameOf(AnnotationMirror annotation) {
        return annotation.getAnnotationType().asElement().toString();
    }

    private static String simpleNameOf(AnnotationMirror annotation) {
        return annotation.getAnnotationType().asElement().getSimpleName().toString();
    }
}
