package io.github.riktigrefactor.java.replaceduplicate;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Comments;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.DynamicAccess;
import io.github.riktigrefactor.java.analysis.Hierarchy;
import io.github.riktigrefactor.java.analysis.OutsideVisibility;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.Roles;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        // The comment above the method would otherwise seem to describe the next declaration.
        int deletedFrom = naive
                ? duplicateStart
                : startOfCommentAbove(duplicateText, duplicateText.lastIndexOf('\n', duplicateStart - 1) + 1);
        int[] range = !naive && sharesALine(compilation, duplicateFile, duplicateStart, duplicateEnd)
                ? new int[] {duplicateStart, duplicateEnd}
                : deletionRange(duplicateText, deletedFrom, duplicateEnd);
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
        return Results.success(
                compilation,
                edits,
                OutsideVisibility.warnings(
                        compilation, List.of(duplicate), "which is deleted in favor of " + keepName + "."));
    }

    private static String bodyText(Compilation compilation, TreePath path) {
        MethodTree tree = (MethodTree) path.getLeaf();
        var unit = path.getCompilationUnit();
        String text = compilation.sources.get(compilation.fileOfUnit.get(unit));
        return text.substring(
                (int) compilation.start(unit, tree.getBody()), (int) compilation.end(unit, tree.getBody()));
    }

    /** The start of the comment lines that end right before {@code lineStart}, or {@code lineStart} without any. */
    private static int startOfCommentAbove(String text, int lineStart) {
        int start = lineStart;
        List<Comments.Comment> comments = Comments.in(text);
        for (int i = comments.size() - 1; i >= 0; i--) {
            Comments.Comment comment = comments.get(i);
            if (comment.end() > start) {
                continue;
            }
            int commentLine = text.lastIndexOf('\n', comment.start()) + 1;
            if (!text.substring(comment.end(), start).matches("[ \\t]*\\r?\\n")
                    || !text.substring(commentLine, comment.start()).isBlank()) {
                break;
            }
            start = commentLine;
        }
        return start;
    }

    /** Whether other code, or a comment that goes on, is on the first or the last line of [start, end). */
    private static boolean sharesALine(Compilation compilation, String file, int start, int end) {
        String text = compilation.sources.get(file);
        int lineStart = text.lastIndexOf('\n', start - 1) + 1;
        int newLine = text.indexOf('\n', end);
        int lineEnd = newLine < 0 ? text.length() : newLine;
        return compilation.tokensByFile.get(file).stream()
                        .anyMatch(token -> token.end() > lineStart && token.end() <= start
                                || token.start() >= end && token.start() < lineEnd)
                || Comments.in(text).stream()
                        .anyMatch(comment -> comment.start() < lineStart && comment.end() > lineStart
                                || comment.start() < lineEnd && comment.end() > lineEnd);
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
                    || method.getModifiers().contains(Modifier.NATIVE)) {
                return Outcome.refuse(
                        RefusalCodes.ENTRY_POINT, "A method is abstract, native, or a constructor.", file, at, at);
            }
            Outcome role = Roles.refusalToChange(compilation, method, file, at);
            if (role != null) {
                return role;
            }
            Hierarchy.Result hierarchy = new Hierarchy(compilation).of(method);
            if (hierarchy.methods().size() != 1 || hierarchy.externalOverridden() != null) {
                return Outcome.refuse(
                        RefusalCodes.DYNAMIC_DISPATCH, "A method takes part in dynamic dispatch.", file, at, at);
            }
        }
        Outcome dynamicAccess = DynamicAccess.refusal(
                compilation, Set.of(duplicate.getSimpleName().toString()));
        if (dynamicAccess != null) {
            return dynamicAccess;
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
        String difference = SameCode.difference(compilation, keep, duplicate);
        if (difference != null) {
            return Outcome.refuse(RefusalCodes.NOT_EQUIVALENT, difference, file, at, at);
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
