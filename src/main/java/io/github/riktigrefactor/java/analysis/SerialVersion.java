package io.github.riktigrefactor.java.analysis;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.FieldModel;
import java.lang.classfile.MethodModel;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;

/**
 * A serializable class without a {@code serialVersionUID} gets one computed from its shape (Java Object Serialization
 * Specification 4.6). When an edit changes that shape, data serialized before the edit can no longer be read.
 */
public final class SerialVersion {
    private static final int FIELD_FLAGS = ClassFile.ACC_PUBLIC
            | ClassFile.ACC_PRIVATE
            | ClassFile.ACC_PROTECTED
            | ClassFile.ACC_STATIC
            | ClassFile.ACC_FINAL
            | ClassFile.ACC_VOLATILE
            | ClassFile.ACC_TRANSIENT;
    private static final int METHOD_FLAGS = ClassFile.ACC_PUBLIC
            | ClassFile.ACC_PRIVATE
            | ClassFile.ACC_PROTECTED
            | ClassFile.ACC_STATIC
            | ClassFile.ACC_FINAL
            | ClassFile.ACC_SYNCHRONIZED
            | ClassFile.ACC_NATIVE
            | ClassFile.ACC_ABSTRACT
            | ClassFile.ACC_STRICT;

    private SerialVersion() {}

    /** The first class whose computed serialVersionUID the edits change, or null. */
    static TypeElement changedBy(Compilation original, Compilation edited, Collection<String> editedFiles) {
        Map<String, TypeElement> before = typesWithOne(original, editedFiles);
        Map<String, TypeElement> after = typesWithOne(edited, editedFiles);
        before.keySet().retainAll(after.keySet());
        if (before.isEmpty()) {
            return null;
        }
        ClassFiles classesBefore = ClassFiles.of(original);
        ClassFiles classesAfter = ClassFiles.of(edited);
        for (var entry : before.entrySet()) {
            String name = entry.getKey();
            if (!partsOf(entry.getValue(), classesBefore.named(name))
                    .equals(partsOf(after.get(name), classesAfter.named(name)))) {
                return entry.getValue();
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

    private static Map<String, TypeElement> typesWithOne(Compilation compilation, Collection<String> files) {
        Map<String, TypeElement> types = new TreeMap<>();
        for (TypeElement type : new SourceTypes(compilation).all) {
            String file =
                    compilation.fileOfUnit.get(compilation.trees.getPath(type).getCompilationUnit());
            if (files.contains(file) && isComputedFor(compilation, type)) {
                types.put(compilation.elements.getBinaryName(type).toString(), type);
            }
        }
        return types;
    }

    /** What the serialVersionUID is computed from, also the members that only the compiler writes. */
    private static Set<String> partsOf(TypeElement type, ClassModel compiled) {
        Set<String> parts = new TreeSet<>();
        for (Modifier modifier : List.of(Modifier.PUBLIC, Modifier.FINAL, Modifier.ABSTRACT)) {
            if (type.getModifiers().contains(modifier)) {
                parts.add("class " + modifier);
            }
        }
        compiled.interfaces().forEach(implemented -> parts.add("implements " + implemented.asInternalName()));
        for (FieldModel field : compiled.fields()) {
            int flags = field.flags().flagsMask() & FIELD_FLAGS;
            boolean isPrivate = (flags & ClassFile.ACC_PRIVATE) != 0;
            if (!isPrivate || (flags & (ClassFile.ACC_STATIC | ClassFile.ACC_TRANSIENT)) == 0) {
                parts.add("field " + field.fieldName() + " " + flags + " " + field.fieldType());
            }
        }
        for (MethodModel method : compiled.methods()) {
            int flags = method.flags().flagsMask() & METHOD_FLAGS;
            if ((flags & ClassFile.ACC_PRIVATE) == 0) {
                parts.add("method " + method.methodName() + " " + flags + " " + method.methodType());
            }
        }
        return parts;
    }
}
