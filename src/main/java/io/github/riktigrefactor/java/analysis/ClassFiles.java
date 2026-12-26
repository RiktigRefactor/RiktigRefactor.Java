package io.github.riktigrefactor.java.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.TypeCheckInstruction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The class files of a program, by binary name. They show what the compiler adds and the syntax trees do not: casts,
 * and members such as the field that keeps a captured local. Making them takes another compilation.
 */
public final class ClassFiles {
    private final Map<String, ClassModel> classes = new TreeMap<>();

    private ClassFiles() {}

    public static ClassFiles of(Compilation compilation) {
        ClassFiles result = new ClassFiles();
        try {
            Path output = Files.createTempDirectory("riktig-classes");
            try {
                List<String> options =
                        new ArrayList<>(compilation.program.settings().options());
                options.addAll(List.of("-proc:none", "-Xlint:none", "-d", output.toString()));
                var errors = compilation.program.compile(options);
                if (!errors.isEmpty()) {
                    throw new IllegalStateException("No class files: " + errors);
                }
                result.read(output);
            } finally {
                delete(output);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return result;
    }

    private void read(Path directory) throws IOException {
        try (var files = Files.walk(directory)) {
            for (Path file :
                    files.filter(name -> name.toString().endsWith(".class")).toList()) {
                String name = directory.relativize(file).toString().replace('\\', '/');
                classes.put(
                        name.substring(0, name.length() - ".class".length()).replace('/', '.'),
                        ClassFile.of().parse(Files.readAllBytes(file)));
            }
        }
    }

    private static void delete(Path directory) throws IOException {
        try (var files = Files.walk(directory)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    /** The class with this binary name, or null. */
    ClassModel named(String binaryName) {
        return classes.get(binaryName);
    }

    /**
     * What the method that finds a serializable lambda or method reference again compares, by the class that has it: the
     * names of the methods that the lambdas were compiled to, or that the references name.
     */
    Map<String, Set<String>> namesOfSerializedLambdas() {
        Map<String, Set<String>> names = new TreeMap<>();
        for (ClassModel type : classes.values()) {
            for (MethodModel method : type.methods()) {
                if (method.methodName().equalsString("$deserializeLambda$")) {
                    names.put(
                            type.thisClass().asInternalName(),
                            method.code().stream()
                                    .flatMap(CodeModel::elementStream)
                                    .filter(ConstantInstruction.class::isInstance)
                                    .map(element -> ((ConstantInstruction) element).constantValue())
                                    .filter(String.class::isInstance)
                                    .map(String.class::cast)
                                    .collect(Collectors.toSet()));
                }
            }
        }
        return names;
    }

    /** How many casts to each type the code of the program has. */
    public Map<String, Long> casts() {
        return classes.values().stream()
                .flatMap(type -> type.methods().stream())
                .map(MethodModel::code)
                .flatMap(code -> code.stream().flatMap(CodeModel::elementStream))
                .filter(element -> element instanceof TypeCheckInstruction check && check.opcode() == Opcode.CHECKCAST)
                .collect(Collectors.groupingBy(
                        element -> ((TypeCheckInstruction) element).type().asInternalName(), Collectors.counting()));
    }
}
