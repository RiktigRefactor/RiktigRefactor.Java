package io.github.riktigrefactor.java.changecomment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.TextEdit;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/**
 * Removes and replaces every comment of the case inputs, and compares the tokens, the syntax tree and the class files
 * before and after, in other ways than the refactoring does.
 */
class EveryCommentTests {
    private static final Path CASES = Path.of("src", "test", "cases");
    private static final Pattern MARKER = Pattern.compile("/\\*(?:\\w+:)?[|\\[\\]]\\*/");

    private static final List<String> NEW_TEXTS = List.of(
            "// a",
            "// a\n  // b",
            "/* a */",
            "/* a\n   b */",
            "/** a */",
            "/// a",
            "/** @deprecated a */",
            "// a */ b",
            "/* a */ b",
            "/* a \\u002a/ b */",
            "// \\user");

    private static final Pattern TOKEN = Pattern.compile("(?s)(?<skipped>//[^\\r\\n]*|/\\*.*?\\*/|\\s+)"
            + "|\"\"\"(?:\\\\.|.)*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'"
            + "|[\\w$.]+|\\+\\+|--|&&|\\|\\||->|::|<<|[-+*/%&|^<>=!]=|.");

    @Test
    void removingOrReplacingItKeepsTheCode() throws IOException {
        int accepted = 0;
        for (Path directory : caseDirectories()) {
            Map<String, String> program = programIn(directory.resolve("input"));
            // The refactoring refuses such a program before it plans an edit.
            if (program.values().stream().anyMatch(text -> Lexer.firstUnsupportedUnicodeEscape(text) >= 0)) {
                continue;
            }
            Map<String, String> classesBefore = null;
            for (var source : program.entrySet()) {
                for (WholeComment comment : WholeComment.allIn(source.getValue())) {
                    for (String newText : withNull(NEW_TEXTS)) {
                        Outcome outcome = CommentEdit.plan(
                                source.getKey(), source.getValue(), comment.start(), comment.end(), newText);
                        if (!(outcome instanceof Outcome.Success success)) {
                            continue;
                        }
                        Map<String, String> edited = TextEdit.apply(program, success.edits());
                        String description = directory + ": " + comment.text() + " -> " + newText;
                        assertEquals(tokens(source.getValue()), tokens(edited.get(source.getKey())), () -> description);
                        if (classesBefore == null) {
                            classesBefore = classFiles(program);
                        }
                        assertEquals(classesBefore, classFiles(edited), () -> description);
                        accepted++;
                    }
                }
            }
        }
        assertTrue(accepted > 1000, "Only " + accepted + " edits were accepted");
    }

    @Test
    void theComparisonsSeeACommentThatTheCompilerReads() {
        String deprecated = "/** @deprecated a */ class A {}";

        assertNotEquals(classFiles(Map.of("A.java", deprecated)), classFiles(Map.of("A.java", "class A {}")));
        assertNotEquals(tokens("a - -b"), tokens("a --b"));
    }

    private static List<Path> caseDirectories() throws IOException {
        try (Stream<Path> paths = Files.walk(CASES)) {
            return paths.filter(path -> Files.isRegularFile(path.resolve("case.json")))
                    .sorted()
                    .toList();
        }
    }

    private static Map<String, String> programIn(Path input) throws IOException {
        Map<String, String> program = new TreeMap<>();
        try (Stream<Path> files = Files.walk(input)) {
            for (Path file :
                    files.filter(path -> path.toString().endsWith(".java")).toList()) {
                program.put(
                        input.relativize(file).toString().replace('\\', '/'),
                        MARKER.matcher(Files.readString(file)).replaceAll(""));
            }
        }
        return program;
    }

    private static List<String> withNull(List<String> texts) {
        List<String> all = new ArrayList<>(texts);
        all.add(null);
        return all;
    }

    private static List<String> tokens(String source) {
        List<String> tokens = new ArrayList<>();
        var matcher = TOKEN.matcher(source);
        while (matcher.find()) {
            if (matcher.group("skipped") == null) {
                tokens.add(matcher.group());
            }
        }
        return tokens;
    }

    /** The class files without line numbers, and the kinds of the nodes of the syntax trees. */
    private static Map<String, String> classFiles(Map<String, String> program) {
        Map<String, String> compiled = new TreeMap<>();
        Map<String, ByteArrayOutputStream> written = new TreeMap<>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        List<JavaFileObject> sources = new ArrayList<>();
        program.forEach((name, text) -> sources.add(new Source(name, text)));
        try (var files = new InMemory(compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8), written)) {
            var task = (JavacTask) compiler.getTask(
                    null, files, diagnostics, List.of("-proc:none", "-g:none", "-Xlint:none"), null, sources);
            for (CompilationUnitTree unit : task.parse()) {
                compiled.put(unit.getSourceFile().getName(), kinds(unit));
            }
            task.analyze();
            task.generate();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .forEach(error -> compiled.put("error " + error.getMessage(null), ""));
        written.forEach((name, bytes) -> compiled.put(name, HexFormat.of().formatHex(bytes.toByteArray())));
        return compiled;
    }

    private static String kinds(CompilationUnitTree unit) {
        StringBuilder kinds = new StringBuilder();
        new TreeScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                kinds.append(tree == null ? "-" : "(" + tree.getKind());
                super.scan(tree, unused);
                kinds.append(tree == null ? "" : ")");
                return null;
            }
        }.scan(unit, null);
        return kinds.toString();
    }

    private static final class Source extends SimpleJavaFileObject {
        private final String text;

        Source(String name, String text) {
            super(URI.create("mem:///" + name), Kind.SOURCE);
            this.text = text;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return text;
        }
    }

    private static final class InMemory extends ForwardingJavaFileManager<JavaFileManager> {
        private final Map<String, ByteArrayOutputStream> written;

        InMemory(JavaFileManager files, Map<String, ByteArrayOutputStream> written) {
            super(files);
            this.written = written;
        }

        @Override
        public JavaFileObject getJavaFileForOutput(
                Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
            return new SimpleJavaFileObject(URI.create("mem:///" + className.replace('.', '/') + ".class"), kind) {
                @Override
                public OutputStream openOutputStream() {
                    return written.computeIfAbsent(className, name -> new ByteArrayOutputStream());
                }
            };
        }
    }
}
