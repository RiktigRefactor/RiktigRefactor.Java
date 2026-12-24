package io.github.riktigrefactor.java.analysis;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.TypeCheckInstruction;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/**
 * The class files of a program, by binary name. They show what the compiler adds and the syntax trees do not: casts,
 * and members such as the field that keeps a captured local. Making them takes another compilation.
 */
public final class ClassFiles {
    private final Map<String, ClassModel> classes = new TreeMap<>();

    private ClassFiles() {}

    public static ClassFiles of(Compilation compilation) {
        Map<String, ByteArrayOutputStream> written = new TreeMap<>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (StandardJavaFileManager standard =
                        compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8);
                var files = new InMemoryOutput(standard, written)) {
            standard.setLocation(StandardLocation.CLASS_PATH, List.of());
            List<JavaFileObject> sources = compilation.sources.entrySet().stream()
                    .<JavaFileObject>map(source -> new Compilation.InMemorySource(source.getKey(), source.getValue()))
                    .toList();
            boolean succeeded = compiler.getTask(
                            null, files, diagnostics, List.of("-proc:none", "-Xlint:none"), null, sources)
                    .call();
            if (!succeeded) {
                throw new IllegalStateException("No class files: " + diagnostics.getDiagnostics());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ClassFiles result = new ClassFiles();
        written.forEach((name, bytes) -> result.classes.put(name, ClassFile.of().parse(bytes.toByteArray())));
        return result;
    }

    /** The class with this binary name, or null. */
    ClassModel named(String binaryName) {
        return classes.get(binaryName);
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

    private static final class InMemoryOutput extends ForwardingJavaFileManager<StandardJavaFileManager> {
        private final Map<String, ByteArrayOutputStream> written;

        InMemoryOutput(StandardJavaFileManager standard, Map<String, ByteArrayOutputStream> written) {
            super(standard);
            this.written = written;
        }

        @Override
        public JavaFileObject getJavaFileForOutput(
                Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
            var bytes = new ByteArrayOutputStream();
            written.put(className, bytes);
            return new SimpleJavaFileObject(URI.create("mem:///" + className + kind.extension), kind) {
                @Override
                public OutputStream openOutputStream() {
                    return bytes;
                }
            };
        }
    }
}
