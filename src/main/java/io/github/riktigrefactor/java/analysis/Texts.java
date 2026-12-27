package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;

/** The string constants that the code of a program spells, whole or in parts that the compiler joins. */
final class Texts {
    private static final Set<String> PRINTING = Set.of("append", "format", "print", "printf", "println");
    private static final Set<String> COMPARING = Set.of(
            "compareTo",
            "compareToIgnoreCase",
            "contains",
            "contentEquals",
            "endsWith",
            "equals",
            "equalsIgnoreCase",
            "indexOf",
            "lastIndexOf",
            "startsWith");

    /**
     * The calls of the JDK that only show a text to people or compare it, so that no name in it is looked up. One is added
     * here only after its documentation was read.
     */
    private static final Map<String, Set<String>> SHOWING_OR_COMPARING = Map.of(
            "java.lang.String", COMPARING,
            "java.lang.Object", COMPARING,
            "java.lang.Comparable", COMPARING,
            "java.io.PrintStream", PRINTING,
            "java.io.PrintWriter", PRINTING,
            "java.io.Console", PRINTING,
            "java.lang.System", Set.of("getLogger"),
            "java.lang.System.Logger", Set.of("log"),
            "java.util.logging.Logger",
                    Set.of(
                            "config",
                            "entering",
                            "exiting",
                            "fine",
                            "finer",
                            "finest",
                            "getLogger",
                            "info",
                            "log",
                            "logp",
                            "severe",
                            "throwing",
                            "warning"));

    private Texts() {}

    /** @param isOnlyShown whether it is an argument of a call that shows it to people or compares it */
    record Text(String file, int start, int end, String value, boolean isOnlyShown) {}

    static List<Text> in(Compilation compilation) {
        List<Text> texts = new ArrayList<>();
        compilation.unitsByFile.forEach((file, unit) -> new TreePathScanner<Void, Void>() {
            @Override
            public Void visitLiteral(LiteralTree literal, Void unused) {
                add(literal);
                return null;
            }

            @Override
            public Void visitBinary(BinaryTree binary, Void unused) {
                return add(binary) ? null : super.visitBinary(binary, unused);
            }

            private boolean add(ExpressionTree tree) {
                String value = constant(compilation, getCurrentPath());
                if (value == null) {
                    return false;
                }
                texts.add(new Text(
                        file,
                        (int) compilation.start(unit, tree),
                        (int) compilation.end(unit, tree),
                        value,
                        isOnlyShown(compilation, getCurrentPath())));
                return true;
            }
        }.scan(new TreePath(unit), null));
        return texts;
    }

    private static boolean isOnlyShown(Compilation compilation, TreePath text) {
        TreePath path = text;
        // A message is often joined from texts and values.
        while (path.getParentPath().getLeaf() instanceof ParenthesizedTree
                || path.getParentPath().getLeaf() instanceof BinaryTree) {
            path = path.getParentPath();
        }
        TreePath parent = path.getParentPath();
        // In "app.Main".equals(name), the text is what the method is called on.
        TreePath call = parent.getLeaf() instanceof MemberSelectTree
                        && parent.getParentPath().getLeaf() instanceof MethodInvocationTree
                ? parent.getParentPath()
                : parent;
        if (!(call.getLeaf() instanceof MethodInvocationTree) && !(call.getLeaf() instanceof NewClassTree)) {
            return false;
        }
        Element called = compilation.trees.getElement(call);
        return called != null
                && called.getEnclosingElement() instanceof TypeElement owner
                && Libraries.isOfThePlatform(compilation, owner)
                && (isAnException(compilation, called, owner)
                        || SHOWING_OR_COMPARING
                                .getOrDefault(owner.getQualifiedName().toString(), Set.of())
                                .contains(called.getSimpleName().toString()));
    }

    private static boolean isAnException(Compilation compilation, Element called, TypeElement owner) {
        return called.getKind() == ElementKind.CONSTRUCTOR && HarmlessPlatform.isThrowable(compilation, owner);
    }

    /** The value of a constant expression that is made of texts, numbers and constant variables. */
    private static String constant(Compilation compilation, TreePath path) {
        return switch (path.getLeaf()) {
            case LiteralTree literal ->
                literal.getValue() == null ? null : literal.getValue().toString();
            case ParenthesizedTree parenthesized ->
                constant(compilation, new TreePath(path, parenthesized.getExpression()));
            case BinaryTree binary
            when binary.getKind() == Tree.Kind.PLUS -> {
                String left = constant(compilation, new TreePath(path, binary.getLeftOperand()));
                String right = constant(compilation, new TreePath(path, binary.getRightOperand()));
                yield left == null || right == null ? null : left + right;
            }
            default ->
                compilation.trees.getElement(path) instanceof VariableElement variable
                                && variable.getConstantValue() != null
                        ? variable.getConstantValue().toString()
                        : null;
        };
    }
}
