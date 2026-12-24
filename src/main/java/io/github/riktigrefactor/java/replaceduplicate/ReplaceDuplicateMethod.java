package io.github.riktigrefactor.java.replaceduplicate;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Hierarchy;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;

/**
 * Points every reference to a duplicate method at an identical method of the same class, and deletes the duplicate.
 * The cursor is on the method to keep; {@code duplicateAt} is a position on the method to delete.
 */
public final class ReplaceDuplicateMethod {
    private ReplaceDuplicateMethod() {}

    public static Outcome run(
            Map<String, String> sources, String file, int keepAt, String duplicateFile, int duplicateAt) {
        return run(sources, file, keepAt, duplicateFile, duplicateAt, false);
    }

    /** The deliberately naive version: compares only the method bodies' text, not what their names bind to. */
    public static Outcome runNaive(
            Map<String, String> sources, String file, int keepAt, String duplicateFile, int duplicateAt) {
        return run(sources, file, keepAt, duplicateFile, duplicateAt, true);
    }

    private static Outcome run(
            Map<String, String> sources,
            String file,
            int keepAt,
            String duplicateFile,
            int duplicateAt,
            boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        ExecutableElement keep = methodAt(compilation, file, keepAt);
        ExecutableElement duplicate = methodAt(compilation, duplicateFile, duplicateAt);
        if (keep == null || duplicate == null) {
            return Outcome.refuse(RefusalCodes.NO_SYMBOL, "A position is not on a method.", file, keepAt, keepAt);
        }
        if (keep.equals(duplicate)) {
            return Outcome.refuse(
                    RefusalCodes.INVALID_SELECTION, "The two positions are the same method.", file, keepAt, keepAt);
        }
        TreePath keepPath = compilation.trees.getPath(keep);
        TreePath duplicatePath = compilation.trees.getPath(duplicate);
        if (keepPath == null || duplicatePath == null) {
            return Outcome.refuse(
                    RefusalCodes.NOT_RENAMEABLE, "A method is not declared in the workspace.", file, keepAt, keepAt);
        }
        MethodTree keepTree = (MethodTree) keepPath.getLeaf();
        MethodTree duplicateTree = (MethodTree) duplicatePath.getLeaf();
        CompilationUnitTree duplicateUnit = duplicatePath.getCompilationUnit();
        String duplicateText = sources.get(duplicateFile);
        int duplicateStart = (int) compilation.start(duplicateUnit, duplicateTree);
        int duplicateEnd = (int) compilation.end(duplicateUnit, duplicateTree);
        if (!naive) {
            Outcome refusal =
                    check(compilation, keep, duplicate, keepTree, duplicateTree, duplicateFile, duplicateStart);
            if (refusal != null) {
                return refusal;
            }
        } else if (!bodyText(compilation, keepPath).equals(bodyText(compilation, duplicatePath))) {
            return Outcome.refuse(RefusalCodes.NOT_EQUIVALENT, "The bodies differ.", file, keepAt, keepAt);
        }
        List<TextEdit> edits = new ArrayList<>();
        int[] range = deletionRange(duplicateText, duplicateStart, duplicateEnd);
        if (!naive) {
            String leading = duplicateText.substring(range[0], duplicateStart);
            String whole = duplicateText.substring(duplicateStart, duplicateEnd);
            if (leading.contains("//") || leading.contains("/*") || whole.contains("//") || whole.contains("/*")) {
                return Outcome.refuse(
                        RefusalCodes.COMMENT_WOULD_BE_LOST,
                        "The duplicate has a comment that would be deleted.",
                        duplicateFile,
                        duplicateStart,
                        duplicateStart);
            }
            int before = lineBefore(duplicateText, duplicateStart);
            if (before >= 0 && before < duplicateStart) {
                String line = duplicateText.substring(before, duplicateStart);
                String trimmed = line.strip();
                if (trimmed.startsWith("//")
                        || trimmed.startsWith("/*")
                        || trimmed.endsWith("*/")
                        || trimmed.startsWith("*")
                        || line.contains("/**")
                        || line.contains("*/")) {
                    return Outcome.refuse(
                            RefusalCodes.COMMENT_WOULD_BE_LOST,
                            "The duplicate has a documentation comment.",
                            duplicateFile,
                            duplicateStart,
                            duplicateStart);
                }
            }
        }
        edits.add(new TextEdit(duplicateFile, range[0], range[1], ""));
        String keepName = keep.getSimpleName().toString();
        for (var entry : compilation.unitsByFile.entrySet()) {
            String unitFile = entry.getKey();
            CompilationUnitTree unit = entry.getValue();
            String text = sources.get(unitFile);
            String[] failure = new String[1];
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitIdentifier(IdentifierTree node, Void unused) {
                    retarget(node, node.getName().toString(), (int) compilation.start(unit, node));
                    return null;
                }

                @Override
                public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                    String name = node.getIdentifier().toString();
                    retarget(node, name, (int) compilation.end(unit, node) - name.length());
                    return super.visitMemberSelect(node, unused);
                }

                @Override
                public Void visitMemberReference(MemberReferenceTree node, Void unused) {
                    String name = node.getName().toString();
                    retarget(node, name, (int) compilation.end(unit, node) - name.length());
                    return super.visitMemberReference(node, unused);
                }

                private void retarget(Tree node, String name, int at) {
                    if (!duplicate.equals(compilation.trees.getElement(getCurrentPath()))) {
                        return;
                    }
                    if (unitFile.equals(duplicateFile) && at >= range[0] && at < range[1]) {
                        return;
                    }
                    if (!text.startsWith(name, at)) {
                        failure[0] = "A reference to the duplicate could not be located.";
                        return;
                    }
                    edits.add(new TextEdit(unitFile, at, at + name.length(), keepName));
                }
            }.scan(new TreePath(unit), null);
            if (failure[0] != null) {
                return Outcome.refuse(RefusalCodes.UNFOLLOWABLE_REFERENCE, failure[0], unitFile, 0, 0);
            }
        }
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        String duplicateKey = Bindings.of(compilation, Map.of()).elementKey(duplicate);
        String keepKey = Bindings.of(compilation, Map.of()).elementKey(keep);
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> "compiler.err.report.access".equals(String.valueOf(error.getCode()))
                        ? RefusalCodes.INACCESSIBLE
                        : RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                old -> Verification.replaceElement(old.binding(), duplicateKey, keepKey));
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return new Outcome.Success(edits, List.of());
    }

    private static String bodyText(Compilation compilation, TreePath path) {
        MethodTree tree = (MethodTree) path.getLeaf();
        var unit = path.getCompilationUnit();
        String text = compilation.sources.get(compilation.fileOfUnit.get(unit));
        return text.substring(
                (int) compilation.start(unit, tree.getBody()), (int) compilation.end(unit, tree.getBody()));
    }

    private static int lineBefore(String text, int position) {
        int lineStart = text.lastIndexOf('\n', position - 1) + 1;
        int previous = lineStart - 1;
        return previous < 0 ? -1 : text.lastIndexOf('\n', previous - 1) + 1;
    }

    /** The whole lines of the method, plus one blank line after it when a blank line comes before it too. */
    private static int[] deletionRange(String text, int start, int end) {
        int lineStart = text.lastIndexOf('\n', start - 1) + 1;
        int lineEnd = text.indexOf('\n', end);
        lineEnd = lineEnd < 0 ? text.length() : lineEnd + 1;
        boolean blankBefore = lineStart >= 2
                && text.substring(text.lastIndexOf('\n', lineStart - 2) + 1, lineStart)
                        .isBlank();
        int nextEnd = text.indexOf('\n', lineEnd);
        boolean blankAfter = nextEnd >= 0 && text.substring(lineEnd, nextEnd).isBlank();
        if (blankBefore && blankAfter) {
            lineEnd = nextEnd + 1;
        }
        return new int[] {lineStart, lineEnd};
    }

    private static Outcome check(
            Compilation compilation,
            ExecutableElement keep,
            ExecutableElement duplicate,
            MethodTree keepTree,
            MethodTree duplicateTree,
            String file,
            int at) {
        if (!keep.getEnclosingElement().equals(duplicate.getEnclosingElement())) {
            return Outcome.refuse(
                    RefusalCodes.TARGET_NOT_SUPPORTED, "The methods are in different classes.", file, at, at);
        }
        for (ExecutableElement method : List.of(keep, duplicate)) {
            if (method.getKind() != ElementKind.METHOD
                    || method.getModifiers().contains(Modifier.ABSTRACT)
                    || method.getModifiers().contains(Modifier.NATIVE)
                    || method.getSimpleName().contentEquals("main")) {
                return Outcome.refuse(
                        RefusalCodes.ENTRY_POINT,
                        "A method is abstract, native, a constructor, or main.",
                        file,
                        at,
                        at);
            }
            Hierarchy.Result hierarchy = new Hierarchy(compilation).of(method);
            if (hierarchy.methods().size() != 1 || hierarchy.externalOverridden() != null) {
                return Outcome.refuse(
                        RefusalCodes.DYNAMIC_DISPATCH, "A method takes part in dynamic dispatch.", file, at, at);
            }
        }
        if (keep.getModifiers().contains(Modifier.SYNCHRONIZED)
                != duplicate.getModifiers().contains(Modifier.SYNCHRONIZED)) {
            return Outcome.refuse(RefusalCodes.NOT_EQUIVALENT, "The methods differ in synchronization.", file, at, at);
        }
        if (!signature(keep).equals(signature(duplicate))
                || !keepTree.getModifiers()
                        .toString()
                        .equals(duplicateTree.getModifiers().toString())) {
            return Outcome.refuse(RefusalCodes.NOT_EQUIVALENT, "The signatures or modifiers differ.", file, at, at);
        }
        String a = fingerprint(compilation, keepTree, keep);
        String b = fingerprint(compilation, duplicateTree, duplicate);
        if (a == null || b == null) {
            return Outcome.refuse(
                    RefusalCodes.NOT_EQUIVALENT, "A body has a class, which is not compared.", file, at, at);
        }
        if (!a.equals(b)) {
            return Outcome.refuse(
                    RefusalCodes.NOT_EQUIVALENT, "The bodies are not identical after binding.", file, at, at);
        }
        return null;
    }

    private static String signature(ExecutableElement method) {
        StringBuilder text = new StringBuilder();
        text.append(method.getReturnType()).append(' ');
        method.getParameters().forEach(p -> text.append(p.asType()).append(','));
        method.getTypeParameters().forEach(p -> text.append(p.getBounds()).append(';'));
        method.getThrownTypes().forEach(t -> text.append(t).append('!'));
        return text.toString();
    }

    /** The body as a sequence of node kinds, with names replaced by what they bind to (parameters by position, and locals by first use). */
    private static String fingerprint(Compilation compilation, MethodTree tree, ExecutableElement method) {
        StringBuilder out = new StringBuilder();
        Map<Element, Integer> locals = new IdentityHashMap<>();
        method.getTypeParameters().forEach(p -> locals.put(p, locals.size()));
        method.getParameters().forEach(p -> locals.put(p, locals.size()));
        boolean[] unsupported = new boolean[1];
        TreePath path = compilation.trees.getPath(method);
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree node, Void unused) {
                if (node == null) {
                    return null;
                }
                if (node instanceof ClassTree) {
                    unsupported[0] = true;
                    return null;
                }
                out.append('(').append(node.getKind());
                if (node instanceof LiteralTree literal) {
                    out.append(':').append(literal.getValue());
                }
                if (node instanceof com.sun.source.tree.LabeledStatementTree
                        || node instanceof com.sun.source.tree.BreakTree
                        || node instanceof com.sun.source.tree.ContinueTree) {
                    out.append(':').append(node.toString().replaceAll("\\s+", ""));
                }
                TreePath current = new TreePath(getCurrentPath(), node);
                Element element = node instanceof com.sun.source.tree.IdentifierTree
                                || node instanceof MemberSelectTree
                                || node instanceof MemberReferenceTree
                                || node instanceof com.sun.source.tree.VariableTree
                        ? compilation.trees.getElement(current)
                        : null;
                if (element != null) {
                    out.append('[').append(describe(element)).append(']');
                }
                if (node instanceof MemberSelectTree select) {
                    out.append('.').append(element == null ? select.getIdentifier() : "");
                }
                if (node instanceof com.sun.source.tree.ExpressionTree
                        && !(node instanceof com.sun.source.tree.IdentifierTree)) {
                    var type = compilation.trees.getTypeMirror(current);
                    out.append('<').append(type).append('>');
                }
                super.scan(node, unused);
                out.append(')');
                return null;
            }

            private String describe(Element element) {
                if (element.equals(method)) {
                    return "self";
                }
                for (Element e = element; e != null; e = e.getEnclosingElement()) {
                    if (e.equals(method)) {
                        return "local" + locals.computeIfAbsent(element, k -> locals.size());
                    }
                }
                return element.getKind() + " "
                        + (element.getEnclosingElement() == null ? "" : element.getEnclosingElement()) + "#" + element;
            }
        }.scan(path.getParentPath() == null ? path : new TreePath(path.getParentPath(), tree.getBody()), null);
        return unsupported[0] ? null : out.toString();
    }

    public static ExecutableElement methodAt(Compilation compilation, String file, int cursor) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        if (unit == null) {
            return null;
        }
        ExecutableElement[] found = new ExecutableElement[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree node, Void unused) {
                if (compilation.start(unit, node) <= cursor
                        && cursor <= compilation.end(unit, node)
                        && compilation.trees.getElement(getCurrentPath()) instanceof ExecutableElement e) {
                    found[0] = e;
                }
                return super.visitMethod(node, unused);
            }

            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                if (compilation.start(unit, node) <= cursor
                        && cursor <= compilation.end(unit, node)
                        && compilation.trees.getElement(getCurrentPath()) instanceof ExecutableElement e) {
                    found[0] = e;
                }
                return null;
            }
        }.scan(new TreePath(unit), null);
        return found[0];
    }
}
