package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.lang.model.element.Element;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/** One parse and full attribution (including flow analysis) of a set of in-memory source files. */
public final class Compilation {
    public final Map<String, String> sources;
    public final Map<String, CompilationUnitTree> unitsByFile = new LinkedHashMap<>();
    public final Map<CompilationUnitTree, String> fileOfUnit = new LinkedHashMap<>();
    public final Map<String, List<Token>> tokensByFile = new LinkedHashMap<>();
    public final List<Diagnostic<? extends JavaFileObject>> errors = new ArrayList<>();
    private final List<Diagnostic<? extends JavaFileObject>> warnings = new ArrayList<>();
    public final DocTrees trees;
    public final Elements elements;
    public final Types types;
    public final SourcePositions positions;

    /** The program that was compiled. */
    public final Program program;

    private final Map<URI, String> nameOfFile = new HashMap<>();
    private final JavacTask task;
    private final Map<Element, Optional<TreePath>> declarations = new HashMap<>();

    Compilation(Program program) {
        this.program = program;
        this.sources = program;
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        StandardJavaFileManager fileManager =
                compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8);
        Program.clearClassPath(fileManager);
        Map<JavaFileObject, String> files = program.files(fileManager);
        files.forEach((file, name) -> nameOfFile.put(file.toUri(), name));
        List<String> options = new ArrayList<>(List.of("-implicit:none", "-Xlint:none"));
        options.addAll(program.settings().options());
        options.add("-proc:none");
        task = (JavacTask) compiler.getTask(null, fileManager, diagnostics, options, null, files.keySet());
        Iterable<? extends CompilationUnitTree> units;
        try {
            units = task.parse();
            // The compiler itself can fail on trees that its parser has made up for what is missing.
            if (diagnostics.getDiagnostics().stream().noneMatch(d -> d.getKind() == Diagnostic.Kind.ERROR)) {
                task.analyze();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (CompilationUnitTree unit : units) {
            String file = nameOf(unit.getSourceFile());
            unitsByFile.put(file, unit);
            fileOfUnit.put(unit, file);
            tokensByFile.put(file, Lexer.tokenize(sources.get(file)));
        }
        for (var diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                errors.add(diagnostic);
            } else if (diagnostic.getKind() == Diagnostic.Kind.WARNING
                    || diagnostic.getKind() == Diagnostic.Kind.MANDATORY_WARNING) {
                warnings.add(diagnostic);
            }
        }
        trees = DocTrees.instance(task);
        elements = task.getElements();
        types = task.getTypes();
        positions = trees.getSourcePositions();
    }

    public static Compilation analyze(Map<String, String> sources) {
        return Program.of(sources).compilation();
    }

    /** The syntax trees of the files alone, which nothing is known about beyond what is written. */
    static Iterable<? extends CompilationUnitTree> parse(Map<String, String> sources) {
        if (sources.isEmpty()) {
            return List.of();
        }
        List<JavaFileObject> files = new ArrayList<>();
        sources.forEach((path, content) -> files.add(new InMemorySource(path, content)));
        JavacTask task = (JavacTask) ToolProvider.getSystemJavaCompiler()
                .getTask(null, null, new DiagnosticCollector<>(), List.of("-proc:none"), null, files);
        try {
            return task.parse();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The syntax trees of the files that have no syntax errors, by the names of the files. */
    static Map<String, CompilationUnitTree> parseThoseWithoutErrors(Map<String, String> sources) {
        Map<String, CompilationUnitTree> units = new LinkedHashMap<>();
        if (sources.isEmpty()) {
            return units;
        }
        // The compiler hands its files back in wrappers of its own.
        Map<URI, String> names = new HashMap<>();
        List<JavaFileObject> files = new ArrayList<>();
        sources.forEach((path, content) -> {
            InMemorySource file = new InMemorySource(path, content);
            files.add(file);
            names.put(file.toUri(), path);
        });
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavacTask task = (JavacTask) ToolProvider.getSystemJavaCompiler()
                .getTask(null, null, diagnostics, withAllErrors(List.of("-proc:none")), null, files);
        try {
            for (CompilationUnitTree unit : task.parse()) {
                units.put(names.get(unit.getSourceFile().toUri()), unit);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (var diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR && diagnostic.getSource() != null) {
                units.remove(names.get(diagnostic.getSource().toUri()));
            }
        }
        return units;
    }

    /** The options, with one that has the compiler report more than the first 100 errors. */
    static List<String> withAllErrors(List<String> options) {
        List<String> all = new ArrayList<>(options);
        all.addAll(List.of("-Xmaxerrs", Integer.toString(Integer.MAX_VALUE)));
        return all;
    }

    /** The first error, or the warning that is one because the build has the compiler fail on warnings. */
    public Diagnostic<? extends JavaFileObject> firstError() {
        var error = errors.getFirst();
        return "compiler.err.warnings.and.werror".equals(error.getCode()) && !warnings.isEmpty()
                ? warnings.getFirst()
                : error;
    }

    /** What the compiler says, with the code when that is in a comment, which the compiler's text does not name. */
    public String messageOf(Diagnostic<? extends JavaFileObject> diagnostic) {
        String message = diagnostic.getMessage(null);
        String file = fileOf(diagnostic);
        boolean isAboutAComment = String.valueOf(diagnostic.getCode()).endsWith("proc.messager");
        if (diagnostic.getKind() != Diagnostic.Kind.ERROR) {
            message = message + " (a warning, on which the build fails)";
        }
        if (file == null || !isAboutAComment || diagnostic.getStartPosition() < 0) {
            return message;
        }
        String line = sources.get(file)
                .substring((int) diagnostic.getStartPosition())
                .lines()
                .findFirst()
                .orElse("");
        return message + ", in the documentation at '" + line.strip() + "'";
    }

    /** The file of the workspace that the diagnostic is in, or null. */
    public String fileOf(Diagnostic<? extends JavaFileObject> diagnostic) {
        return diagnostic.getSource() == null ? null : nameOf(diagnostic.getSource());
    }

    private String nameOf(JavaFileObject file) {
        return nameOfFile.get(file.toUri());
    }

    /** Writes the class files to the directory that the options name. Nothing else can be asked afterwards. */
    public void writeClasses() {
        try {
            task.generate();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The declaration of the element, or null when no source has it. Searching for it reads its whole file. */
    TreePath pathTo(Element element) {
        return declarations
                .computeIfAbsent(element, searched -> Optional.ofNullable(trees.getPath(searched)))
                .orElse(null);
    }

    public long start(CompilationUnitTree unit, com.sun.source.tree.Tree tree) {
        return positions.getStartPosition(unit, tree);
    }

    public long end(CompilationUnitTree unit, com.sun.source.tree.Tree tree) {
        return positions.getEndPosition(unit, tree);
    }

    static final class InMemorySource extends SimpleJavaFileObject {
        final String path;
        private final String content;

        InMemorySource(String path, String content) {
            super(toUri(path), Kind.SOURCE);
            this.path = path;
            this.content = content;
        }

        private static URI toUri(String path) {
            try {
                return new URI("mem", null, "/" + path, null);
            } catch (URISyntaxException e) {
                throw new IllegalArgumentException(path, e);
            }
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return content;
        }
    }
}
