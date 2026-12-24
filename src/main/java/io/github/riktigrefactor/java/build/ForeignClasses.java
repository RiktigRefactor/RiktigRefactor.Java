package io.github.riktigrefactor.java.build;

import java.io.IOException;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Classes that the build made, but not by compiling Java code, such as those of Kotlin. The tool can't make them
 * itself, so it takes them as the build left them.
 */
final class ForeignClasses {
    private ForeignClasses() {}

    /** The class files below a directory that were not compiled from Java, relative to it. */
    static List<Path> in(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (var files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(".class"))
                    .filter(file -> !isCompiledFromJava(file))
                    .map(directory::relativize)
                    .toList();
        }
    }

    private static boolean isCompiledFromJava(Path classFile) {
        try {
            return isCompiledFromJava(Files.readAllBytes(classFile));
        } catch (IOException e) {
            return false;
        }
    }

    static boolean isCompiledFromJava(byte[] classFile) {
        try {
            return ClassFile.of()
                    .parse(classFile)
                    .findAttribute(Attributes.sourceFile())
                    .map(source -> source.sourceFile().stringValue().endsWith(".java"))
                    // The compiler can be told to leave it out. A module declaration without it is made by a tool.
                    .orElseGet(() -> !isModule(classFile));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean isModule(byte[] classFile) {
        return ClassFile.of().parse(classFile).isModuleInfo();
    }

    /** Whether a path of a class path, in the copy of a build, has such classes. */
    static boolean isAmong(Path path, ProjectBuild build) {
        try {
            return Files.isRegularFile(path) ? !path.startsWith(build.copy()) : !in(path).isEmpty();
        } catch (IOException e) {
            return true;
        }
    }
}
