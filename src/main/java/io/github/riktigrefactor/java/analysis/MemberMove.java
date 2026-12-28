package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;

/**
 * Moves a member declaration from one class to another: qualifies names that resolved through the source's scope,
 * deletes the declaration, and inserts its edited copy at the end of the target's body, with the imports it needs.
 */
public final class MemberMove {
    private final Compilation compilation;
    private final Element member;
    private final TypeElement source;
    private final TypeElement target;
    private final String sourceFile;
    private final String targetFile;
    private final CompilationUnitTree sourceUnit;
    private final int declarationStart;
    private final int declarationEnd;

    /** Edits inside the moved declaration, in the coordinates of the original text. */
    public final List<TextEdit> innerEdits = new ArrayList<>();

    private final TypeNames typeNames;

    /** The edit that inserts the declaration into the target. */
    private TextEdit movedCopy;

    public MemberMove(Compilation compilation, Element member, TypeElement target, TypeNames typeNames) {
        this.compilation = compilation;
        this.typeNames = typeNames;
        this.member = member;
        this.source = (TypeElement) member.getEnclosingElement();
        this.target = target;
        TreePath path = compilation.pathTo(member);
        this.sourceUnit = path.getCompilationUnit();
        this.sourceFile = compilation.fileOfUnit.get(sourceUnit);
        this.targetFile = compilation.fileOfUnit.get(compilation.pathTo(target).getCompilationUnit());
        this.declarationStart = (int) compilation.start(sourceUnit, path.getLeaf());
        this.declarationEnd = (int) compilation.end(sourceUnit, path.getLeaf());
    }

    public String sourceFile() {
        return sourceFile;
    }

    public String targetFile() {
        return targetFile;
    }

    /** Whether an edit lies inside the moved declaration, so it must be an inner edit of the copy. */
    public boolean isInside(String file, TextEdit edit) {
        return file.equals(sourceFile) && declarationStart <= edit.start() && edit.end() <= declarationEnd;
    }

    /** Names in the moved declaration that resolved through the source's scope are qualified with the source. */
    public void qualifySourceScope(TreePath path) {
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(IdentifierTree tree, Void unused) {
                Element element = compilation.trees.getElement(getCurrentPath());
                int start = (int) compilation.start(sourceUnit, tree);
                if (element == null || element.equals(member) || start < 0) {
                    return null;
                }
                if (element instanceof TypeElement type) {
                    boolean isSeenAsBefore = type.getNestingKind() == NestingKind.TOP_LEVEL
                            && (sourceFile.equals(targetFile)
                                    || Support.packageOf(type).equals(Support.packageOf(target)));
                    if (!isSeenAsBefore
                            && (type.getNestingKind() == NestingKind.TOP_LEVEL
                                    || type.getNestingKind() == NestingKind.MEMBER)) {
                        String reference = typeNames.of(type, targetFile);
                        if (!reference.contentEquals(tree.getName())) {
                            innerEdits.add(new TextEdit(
                                    sourceFile, start, start + tree.getName().length(), reference));
                        }
                    }
                    return null;
                }
                boolean isStaticMemberOfSourceScope = (element.getKind() == ElementKind.FIELD
                                || element.getKind() == ElementKind.METHOD)
                        && Support.isStatic(element)
                        && element.getEnclosingElement() instanceof TypeElement owner
                        && compilation.types.isSubtype(
                                compilation.types.erasure(source.asType()), compilation.types.erasure(owner.asType()));
                if (isStaticMemberOfSourceScope) {
                    innerEdits.add(TextEdit.insert(sourceFile, start, typeNames.of(source, targetFile) + "."));
                }
                return null;
            }
        }.scan(path, null);
    }

    /**
     * The start of the comments that go with the declaration: its documentation comment, and those above it, or in
     * front of it, without an empty line between. One that ends a line of other code stays with that.
     */
    private int startWithComments(String text, List<Comments.Comment> comments) {
        int start = declarationStart;
        boolean hasDocumentation = false;
        for (Comments.Comment comment : comments.reversed()) {
            if (comment.end() > start || !text.substring(comment.end(), start).isBlank()) {
                continue;
            }
            boolean isNext = text.substring(comment.end(), start)
                            .chars()
                            .filter(c -> c == '\n')
                            .count()
                    <= 1;
            String source = text.substring(comment.start(), comment.end());
            boolean isDocumentation = source.startsWith("/**") || source.startsWith("///");
            int line = text.lastIndexOf('\n', comment.start() - 1) + 1;
            boolean beginsItsLine = text.substring(line, comment.start()).isBlank();
            boolean isInFront = line == text.lastIndexOf('\n', declarationStart - 1) + 1;
            if (!beginsItsLine && !isInFront || !isNext && !(isDocumentation && !hasDocumentation)) {
                break;
            }
            hasDocumentation |= isDocumentation;
            start = comment.start();
        }
        return start;
    }

    /** The end of a comment that ends the declaration's last line, or of the declaration. */
    private int endWithComment(String text, List<Comments.Comment> comments) {
        for (Comments.Comment comment : comments) {
            if (comment.start() >= declarationEnd) {
                int lineEnd = text.indexOf('\n', comment.end());
                boolean isAlone =
                        text.substring(declarationEnd, comment.start()).isBlank()
                                && text.substring(comment.end(), lineEnd < 0 ? text.length() : lineEnd)
                                        .isBlank();
                boolean isOnTheLine =
                        text.substring(declarationEnd, comment.start()).indexOf('\n') < 0;
                return isAlone && isOnTheLine ? comment.end() : declarationEnd;
            }
        }
        return declarationEnd;
    }

    /** Has the moved declaration suppress warnings of the categories too. */
    public void suppress(List<String> categories) {
        if (categories.isEmpty()) {
            return;
        }
        var declaration = compilation.pathTo(member).getLeaf();
        var modifiers = declaration instanceof MethodTree method
                ? method.getModifiers()
                : ((VariableTree) declaration).getModifiers();
        innerEdits.addAll(LintWarnings.suppress(
                compilation, sourceUnit, modifiers, declarationStart, categories, "\n" + indentationInTheTarget()));
    }

    /**
     * The warnings that the moved declaration gives in the target, though it gave none of the kind where it was; none
     * if it was not moved.
     *
     * @param edits all edits of the refactoring, those of {@link #moveDeclaration} among them
     */
    public List<String> addedWarnings(List<TextEdit> edits) {
        if (movedCopy == null) {
            return List.of();
        }
        return LintWarnings.added(
                compilation,
                new LintWarnings.Range(sourceFile, declarationStart, declarationEnd),
                TextEdit.apply(compilation.sources, edits),
                List.of(LintWarnings.placeOf(movedCopy, edits)));
    }

    /**
     * Deletes the declaration (with its line and its comments) and inserts its edited copy at the end of the target's
     * body.
     */
    public void moveDeclaration(List<TextEdit> edits) {
        String text = compilation.sources.get(sourceFile);
        List<Comments.Comment> comments = Comments.in(text);
        int movedStart = startWithComments(text, comments);
        int movedEnd = endWithComment(text, comments);
        int deleteStart = movedStart;
        while (deleteStart > 0 && (text.charAt(deleteStart - 1) == ' ' || text.charAt(deleteStart - 1) == '\t')) {
            deleteStart--;
        }
        int deleteEnd = movedEnd;
        boolean wholeLine = deleteStart == 0 || text.charAt(deleteStart - 1) == '\n';
        if (wholeLine) {
            int lineEnd = deleteEnd;
            while (lineEnd < text.length() && (text.charAt(lineEnd) == ' ' || text.charAt(lineEnd) == '\t')) {
                lineEnd++;
            }
            if (lineEnd < text.length() && text.charAt(lineEnd) == '\n') {
                deleteEnd = lineEnd + 1;
                int afterBlank = deleteEnd;
                while (afterBlank < text.length()
                        && (text.charAt(afterBlank) == ' ' || text.charAt(afterBlank) == '\t')) {
                    afterBlank++;
                }
                String previousLine = deleteStart == 0
                        ? ""
                        : text.substring(text.lastIndexOf('\n', deleteStart - 2) + 1, deleteStart - 1)
                                .strip();
                boolean nextEmptyLineGoesToo = previousLine.isEmpty() || previousLine.endsWith("{");
                if (nextEmptyLineGoesToo && afterBlank < text.length() && text.charAt(afterBlank) == '\n') {
                    deleteEnd = afterBlank + 1;
                } else if (previousLine.isEmpty()
                        && deleteStart > 0
                        && afterBlank < text.length()
                        && text.charAt(afterBlank) == '}') {
                    deleteStart = text.lastIndexOf('\n', deleteStart - 2) + 1;
                }
            } else {
                deleteStart = movedStart;
            }
        } else {
            deleteStart = movedStart;
        }
        edits.add(new TextEdit(sourceFile, deleteStart, deleteEnd, ""));

        CompilationUnitTree targetUnit = compilation.unitsByFile.get(targetFile);
        ClassTree targetTree = (ClassTree) compilation.pathTo(target).getLeaf();
        int closingBrace = (int) compilation.end(targetUnit, targetTree) - 1;
        String targetText = compilation.sources.get(targetFile);
        int lineStart = targetText.lastIndexOf('\n', closingBrace - 1) + 1;
        String closingIndent = indentationAt(targetText, lineStart);
        String memberIndent = indentationInTheTarget();
        boolean emptyBody = targetTree.getMembers().stream().allMatch(m -> compilation.end(targetUnit, m) < 0);
        boolean braceOnOwnLine = targetText.substring(lineStart, closingBrace).isBlank();
        int insertAt = lineStart;
        int replacedTo = lineStart;
        String prefix = (emptyBody ? "" : "\n") + memberIndent;
        String suffix = "\n";
        if (!braceOnOwnLine) {
            insertAt = closingBrace;
            replacedTo = closingBrace;
            while (Character.isWhitespace(targetText.charAt(insertAt - 1))) {
                insertAt--;
            }
            prefix = "\n" + prefix;
            suffix = "\n" + closingIndent;
        }
        indent(text, movedStart, movedEnd, memberIndent);
        movedCopy = TextEdit.copy(
                compilation.sources,
                targetFile,
                insertAt,
                replacedTo,
                sourceFile,
                movedStart,
                movedEnd,
                prefix,
                suffix,
                innerEdits);
        edits.add(movedCopy);
    }

    /** The indentation that members of the target get. */
    private String indentationInTheTarget() {
        ClassTree targetTree = (ClassTree) compilation.pathTo(target).getLeaf();
        int closingBrace = (int) compilation.end(compilation.unitsByFile.get(targetFile), targetTree) - 1;
        String text = compilation.sources.get(targetFile);
        return indentationAt(text, text.lastIndexOf('\n', closingBrace - 1) + 1) + "    ";
    }

    /** Gives the lines after the first the indentation of the target, but for those inside a text block. */
    private void indent(String text, int movedStart, int movedEnd, String memberIndent) {
        String sourceIndent = indentationAt(text, text.lastIndexOf('\n', declarationStart - 1) + 1);
        if (sourceIndent.equals(memberIndent)) {
            return;
        }
        List<TextEdit> indentation = new ArrayList<>();
        for (int line = text.indexOf('\n', movedStart) + 1;
                line > 0 && line < movedEnd;
                line = text.indexOf('\n', line) + 1) {
            int start = line;
            int end = line + sourceIndent.length();
            boolean isInsideAToken = compilation.tokensByFile.get(sourceFile).stream()
                    .anyMatch(token -> token.start() < start && start < token.end());
            boolean isInsideAnEdit = innerEdits.stream().anyMatch(edit -> edit.start() < end && start < edit.end());
            if (text.startsWith(sourceIndent, line) && !isInsideAToken && !isInsideAnEdit) {
                indentation.add(new TextEdit(sourceFile, start, end, memberIndent));
            }
        }
        innerEdits.addAll(indentation);
    }

    private static String indentationAt(String text, int lineStart) {
        int end = lineStart;
        while (end < text.length() && (text.charAt(end) == ' ' || text.charAt(end) == '\t')) {
            end++;
        }
        return text.substring(lineStart, end);
    }
}
