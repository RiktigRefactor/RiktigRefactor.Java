package io.github.riktigrefactor.java.inlinevariable;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Expressions;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.VariableElement;

/**
 * Replaces every use of a local variable that is assigned once, from an initializer that cannot throw, have an effect
 * or change, with that initializer, and deletes the declaration. The cursor is on the variable's name, at its
 * declaration or at a use.
 */
public final class InlineVariable {
    private InlineVariable() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive Inline Variable: inlines any initializer with no checks and no verification. */
    public static Outcome runNaive(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, true);
    }

    private static Outcome run(Map<String, String> sources, String file, int cursor, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = sources.get(file);
        Support support = new Support(compilation);
        VariableElement variable = variableAt(compilation, unit, cursor);
        if (variable == null || variable.getKind() != ElementKind.LOCAL_VARIABLE) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL, "The cursor is not on a local variable.", file, cursor, cursor);
        }
        TreePath declarationPath = compilation.trees.getPath(variable);
        VariableTree declaration = (VariableTree) declarationPath.getLeaf();
        long declarationStart = compilation.start(unit, declaration);
        long declarationEnd = compilation.end(unit, declaration);
        if (declaration.getInitializer() == null) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The variable has no initializer.", file, declarationStart);
        }
        List<Tree> siblings = new ArrayList<>();
        Tree container = declarationPath.getParentPath().getLeaf();
        if (container instanceof BlockTree block) {
            siblings.addAll(block.getStatements());
        } else if (container instanceof CaseTree caseTree) {
            siblings.addAll(caseTree.getStatements());
        } else {
            return refuse(
                    RefusalCodes.NO_STATEMENT_CONTEXT,
                    "The declaration is not directly in a block.",
                    file,
                    declarationStart);
        }
        int after = (int) declarationEnd;
        while (after < text.length() && Character.isWhitespace(text.charAt(after))) {
            after++;
        }
        int before = (int) declarationStart - 1;
        while (before >= 0 && Character.isWhitespace(text.charAt(before))) {
            before--;
        }
        if (text.charAt(Math.max(0, (int) declarationEnd - 1)) == ','
                || text.charAt(after) == ','
                || (before >= 0 && text.charAt(before) == ',')) {
            return refuse(
                    RefusalCodes.MULTIPLE_DECLARATORS,
                    "The declaration declares several variables.",
                    file,
                    declarationStart);
        }
        TreePath initializer = new TreePath(declarationPath, declaration.getInitializer());
        if (!naive) {
            if (!support.isNeverReassigned(variable)) {
                return refuse(
                        RefusalCodes.NOT_EFFECTIVELY_FINAL,
                        "The variable is assigned more than once.",
                        file,
                        declarationStart);
            }
            if (!isStable(compilation, support, initializer)) {
                return refuse(
                        RefusalCodes.EVALUATION_ORDER,
                        "The initializer is not a literal, or an expression of literals and unchanging locals that cannot throw, so evaluating it at each use could differ.",
                        file,
                        declarationStart);
            }
            if (!Expressions.isConstant(compilation, initializer)
                    && Support.unparenthesized(declaration.getInitializer()) instanceof BinaryTree
                    && !compilation.trees.getTypeMirror(initializer).getKind().isPrimitive()) {
                return refuse(
                        RefusalCodes.EVALUATION_ORDER,
                        "The initializer creates a string, so each use would get an object of its own.",
                        file,
                        declarationStart);
            }
            if (!compilation.types.isSameType(variable.asType(), compilation.trees.getTypeMirror(initializer))) {
                return refuse(
                        RefusalCodes.TARGET_TYPED_EXPRESSION,
                        "The variable's type differs from the initializer's type, so uses would convert differently.",
                        file,
                        declarationStart);
            }
            String declarationText =
                    text.substring((int) declarationStart, (int) compilation.start(unit, declaration.getInitializer()));
            if (declarationText.contains("//") || declarationText.contains("/*")) {
                return refuse(
                        RefusalCodes.COMMENT_WOULD_BE_LOST,
                        "A comment in the declaration would be deleted.",
                        file,
                        declarationStart);
            }
        }
        List<TreePath> uses = new ArrayList<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                if (variable.equals(compilation.trees.getElement(getCurrentPath()))) {
                    uses.add(getCurrentPath());
                }
                return null;
            }
        }.scan(new TreePath(unit), null);
        if (uses.isEmpty()) {
            return refuse(RefusalCodes.NO_USES, "The variable is never used.", file, declarationStart);
        }
        if (!naive && variable.getConstantValue() == null && Expressions.isConstant(compilation, initializer)) {
            for (TreePath use : uses) {
                if (Expressions.wouldFormAConstant(compilation, use, variable)) {
                    return refuse(
                            RefusalCodes.CONSTANT_EXPRESSION,
                            "With the value in the variable's place, an expression here would be a compile-time constant, which can change conversions and the identity of strings.",
                            file,
                            compilation.start(unit, use.getLeaf()));
                }
            }
        }
        int initializerStart = (int) compilation.start(unit, declaration.getInitializer());
        int initializerEnd = (int) compilation.end(unit, declaration.getInitializer());
        boolean needsParentheses = !(declaration.getInitializer() instanceof LiteralTree
                || declaration.getInitializer() instanceof IdentifierTree
                || declaration.getInitializer() instanceof ParenthesizedTree);
        List<TextEdit> edits = new ArrayList<>();
        for (TreePath use : uses) {
            int start = (int) compilation.start(unit, use.getLeaf());
            int end = (int) compilation.end(unit, use.getLeaf());
            edits.add(TextEdit.copy(
                    sources,
                    file,
                    start,
                    end,
                    file,
                    initializerStart,
                    initializerEnd,
                    needsParentheses ? "(" : "",
                    needsParentheses ? ")" : "",
                    List.of()));
        }
        int removeStart = (int) declarationStart;
        int removeEnd = (int) declarationEnd;
        int lineStart = text.lastIndexOf('\n', removeStart - 1) + 1;
        int lineEnd = text.indexOf('\n', removeEnd);
        if (lineEnd >= 0
                && text.substring(lineStart, removeStart).isBlank()
                && text.substring(removeEnd, lineEnd).isBlank()) {
            removeStart = lineStart;
            removeEnd = lineEnd + 1;
        }
        edits.add(new TextEdit(file, removeStart, removeEnd, ""));
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                binding -> bindingAfterCopies(binding, file, initializerStart, initializerEnd, uses.size()));
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        return new Outcome.Success(edits, List.of());
    }

    /** Every use receives its own copy of the initializer, so a binding inside it is found once per use. */
    private static String bindingAfterCopies(
            Bindings.Binding binding, String file, int initializerStart, int initializerEnd, int useCount) {
        if (!binding.file().equals(file) || binding.start() < initializerStart || binding.end() > initializerEnd) {
            return binding.binding();
        }
        return String.join(" ; ", java.util.Collections.nCopies(useCount, binding.binding()));
    }

    public static VariableElement variableAt(Compilation compilation, CompilationUnitTree unit, int cursor) {
        VariableElement[] found = new VariableElement[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitVariable(VariableTree node, Void unused) {
                if (inName(node.getName().toString(), compilation.start(unit, node), compilation.end(unit, node))
                        && compilation.trees.getElement(getCurrentPath()) instanceof VariableElement v) {
                    found[0] = v;
                }
                return super.visitVariable(node, unused);
            }

            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                long start = compilation.start(unit, node);
                if (start <= cursor
                        && cursor <= compilation.end(unit, node)
                        && compilation.trees.getElement(getCurrentPath()) instanceof VariableElement v) {
                    found[0] = v;
                }
                return null;
            }

            private boolean inName(String name, long start, long end) {
                String text = compilation.sources.get(compilation.fileOfUnit.get(unit));
                int at = text.indexOf(name, (int) start);
                while (at >= 0 && at < end) {
                    boolean boundary = (at == 0 || !Character.isJavaIdentifierPart(text.charAt(at - 1)))
                            && !Character.isJavaIdentifierPart(text.charAt(at + name.length()));
                    if (boundary && at <= cursor && cursor <= at + name.length()) {
                        return true;
                    }
                    at = text.indexOf(name, at + 1);
                }
                return false;
            }
        }.scan(new TreePath(unit), null);
        return found[0];
    }

    /** A literal, or an expression of those and never-reassigned locals, through operators that cannot throw. */
    private static boolean isStable(Compilation compilation, Support support, TreePath path) {
        Tree tree = path.getLeaf();
        return switch (tree) {
            case LiteralTree literal -> literal.getKind() != Tree.Kind.NULL_LITERAL;
            case ParenthesizedTree t -> isStable(compilation, support, new TreePath(path, t.getExpression()));
            case UnaryTree t ->
                switch (t.getKind()) {
                    case UNARY_MINUS, UNARY_PLUS, LOGICAL_COMPLEMENT, BITWISE_COMPLEMENT ->
                        isPrimitiveOrString(compilation, new TreePath(path, t.getExpression()))
                                && isStable(compilation, support, new TreePath(path, t.getExpression()));
                    default -> false;
                };
            case BinaryTree t ->
                switch (t.getKind()) {
                    case DIVIDE, REMAINDER -> false;
                    default ->
                        isPrimitiveOrString(compilation, new TreePath(path, t.getLeftOperand()))
                                && isPrimitiveOrString(compilation, new TreePath(path, t.getRightOperand()))
                                && isStable(compilation, support, new TreePath(path, t.getLeftOperand()))
                                && isStable(compilation, support, new TreePath(path, t.getRightOperand()));
                };
            case IdentifierTree t -> {
                Element element = compilation.trees.getElement(path);
                yield element instanceof VariableElement v
                        && (v.getKind() == ElementKind.LOCAL_VARIABLE || v.getKind() == ElementKind.PARAMETER)
                        && !t.getName().contentEquals("this")
                        && support.isNeverReassigned(v);
            }
            default -> false;
        };
    }

    private static boolean isPrimitiveOrString(Compilation compilation, TreePath path) {
        var type = compilation.trees.getTypeMirror(path);
        return type != null && (type.getKind().isPrimitive() || "java.lang.String".equals(type.toString()));
    }

    private static Outcome refuse(String code, String message, String file, long at) {
        return Outcome.refuse(code, message, file, (int) at, (int) at);
    }
}
