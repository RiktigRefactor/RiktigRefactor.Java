package io.github.riktigrefactor.java.analysis;

import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/**
 * Sources, by their names in the workspace, that know how they are compiled. A plain map of sources stands for a
 * program that is compiled against the JDK alone.
 *
 * <p>A program is compiled once, however often it is asked for, and so is the last edited version of it.
 */
public final class Program extends AbstractMap<String, String> {
    private final Map<String, String> sources;
    private final CompilerSettings settings;
    private Compilation compilation;
    private List<LintWarnings.Warning> lintWarnings;
    private Program edited;
    private Predicate<String> isPackageAlsoOutside = packageName -> false;

    private Program(Map<String, String> sources, CompilerSettings settings) {
        this.sources = Collections.unmodifiableMap(new LinkedHashMap<>(sources));
        this.settings = settings;
    }

    public static Program of(Map<String, String> sources, CompilerSettings settings) {
        return new Program(sources, settings);
    }

    /** The same program, of a workspace around which the packages that the test holds for have files too. */
    public Program withPackagesAlsoOutside(Predicate<String> isAlsoOutside) {
        Program result = new Program(sources, settings);
        result.isPackageAlsoOutside = isAlsoOutside;
        return result;
    }

    boolean isPackageAlsoOutside(String packageName) {
        return isPackageAlsoOutside.test(packageName);
    }

    static Program of(Map<String, String> sources) {
        return sources instanceof Program program ? program : new Program(sources, CompilerSettings.JDK_ALONE);
    }

    /** The same program with other texts. */
    Program with(Map<String, String> changedSources) {
        if (edited == null || !edited.sources.equals(changedSources)) {
            edited = new Program(changedSources, settings);
            edited.isPackageAlsoOutside = isPackageAlsoOutside;
        }
        return edited;
    }

    @Override
    public Set<Entry<String, String>> entrySet() {
        return sources.entrySet();
    }

    @Override
    public String get(Object file) {
        return sources.get(file);
    }

    @Override
    public boolean containsKey(Object file) {
        return sources.containsKey(file);
    }

    Compilation compilation() {
        if (compilation == null) {
            compilation = new Compilation(this);
        }
        return compilation;
    }

    /** What {@code -Xlint:all} warns about. */
    List<LintWarnings.Warning> lintWarnings() {
        if (lintWarnings == null) {
            var compiler = ToolProvider.getSystemJavaCompiler();
            var diagnostics = new DiagnosticCollector<JavaFileObject>();
            List<String> options = new ArrayList<>(settings.options());
            options.addAll(List.of("-Xlint:all", "-Xmaxwarns", String.valueOf(Integer.MAX_VALUE)));
            options.addAll(List.of("-implicit:none", "-proc:none"));
            try (StandardJavaFileManager fileManager =
                    compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
                clearClassPath(fileManager);
                Map<JavaFileObject, String> files = files(fileManager);
                Map<URI, String> names = new HashMap<>();
                files.forEach((file, name) -> names.put(file.toUri(), name));
                var task = (JavacTask) compiler.getTask(null, fileManager, diagnostics, options, null, files.keySet());
                task.analyze();
                lintWarnings = new ArrayList<>();
                for (var diagnostic : diagnostics.getDiagnostics()) {
                    String category = LintWarnings.categoryOf(diagnostic.toString());
                    if (category != null && diagnostic.getSource() != null) {
                        lintWarnings.add(new LintWarnings.Warning(
                                category,
                                new LintWarnings.Range(
                                        names.get(diagnostic.getSource().toUri()),
                                        diagnostic.getPosition(),
                                        diagnostic.getPosition())));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return lintWarnings;
    }

    CompilerSettings settings() {
        return settings;
    }

    /** The sources as the compiler gets them, with the name of each. */
    Map<JavaFileObject, String> files(StandardJavaFileManager fileManager) {
        Map<JavaFileObject, String> files = new LinkedHashMap<>();
        if (settings.fileOf() == null) {
            sources.forEach((name, text) -> files.put(new Compilation.InMemorySource(name, text), name));
            return files;
        }
        Map<Path, String> names = new HashMap<>();
        try {
            for (var source : sources.entrySet()) {
                Path file = settings.fileOf().apply(source.getKey());
                Files.createDirectories(file.getParent());
                Files.writeString(file, source.getValue(), StandardCharsets.UTF_8);
                names.put(file, source.getKey());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (JavaFileObject file : fileManager.getJavaFileObjectsFromPaths(names.keySet())) {
            files.put(file, names.get(fileManager.asPath(file)));
        }
        return files;
    }

    /** So that what is in the current directory is not on it. */
    static void clearClassPath(StandardJavaFileManager fileManager) {
        try {
            fileManager.setLocation(StandardLocation.CLASS_PATH, List.of());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Compiles with other options than the program's own, and returns the errors. */
    public List<Diagnostic<?>> compile(List<String> options) {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (StandardJavaFileManager fileManager =
                compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            clearClassPath(fileManager);
            boolean succeeded = compiler.getTask(
                            null,
                            fileManager,
                            diagnostics,
                            options,
                            null,
                            files(fileManager).keySet())
                    .call();
            List<Diagnostic<?>> errors = new ArrayList<>();
            diagnostics.getDiagnostics().stream()
                    .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                    .forEach(errors::add);
            if (!succeeded && errors.isEmpty()) {
                throw new IllegalStateException("The compiler failed without an error");
            }
            return errors;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
