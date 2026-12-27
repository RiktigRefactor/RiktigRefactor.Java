package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.VariableElement;

/** The texts that the code shows an expression to be, or to be made of. */
final class TextsOf {
    private final Compilation compilation;
    private final Map<ExpressionTree, String> texts;
    private final Set<Element> followed = new HashSet<>();

    TextsOf(Compilation compilation, Map<ExpressionTree, String> texts) {
        this.compilation = compilation;
        this.texts = texts;
    }

    void add(TreePath path) {
        ExpressionTree tree = (ExpressionTree) path.getLeaf();
        String constant = constant(path);
        if (constant != null) {
            texts.put(tree, constant);
            return;
        }
        switch (tree) {
            case ParenthesizedTree parenthesized -> add(path, parenthesized.getExpression());
            case TypeCastTree cast -> add(path, cast.getExpression());
            case BinaryTree binary -> {
                add(path, binary.getLeftOperand());
                add(path, binary.getRightOperand());
            }
            case ConditionalExpressionTree conditional -> {
                add(path, conditional.getTrueExpression());
                add(path, conditional.getFalseExpression());
            }
            case NewArrayTree array
            when array.getInitializers() != null -> array.getInitializers().forEach(value -> add(path, value));
            // What a call gets can be in what it returns, such as a list.
            case MethodInvocationTree call -> call.getArguments().forEach(argument -> add(path, argument));
            case NewClassTree creation -> creation.getArguments().forEach(argument -> add(path, argument));
            default -> addInitializer(path);
        }
    }

    private void add(TreePath parent, ExpressionTree tree) {
        add(new TreePath(parent, tree));
    }

    private void addInitializer(TreePath path) {
        if (compilation.trees.getElement(path) instanceof VariableElement variable && followed.add(variable)) {
            TreePath declaration = compilation.pathTo(variable);
            if (declaration != null
                    && declaration.getLeaf() instanceof VariableTree tree
                    && tree.getInitializer() != null) {
                add(declaration, tree.getInitializer());
            }
        }
    }

    /** The value of a constant expression that is a text, or of a part of one, such as a number. */
    private String constant(TreePath path) {
        return switch (path.getLeaf()) {
            case LiteralTree literal ->
                literal.getValue() == null ? null : literal.getValue().toString();
            case ParenthesizedTree parenthesized -> constant(new TreePath(path, parenthesized.getExpression()));
            case BinaryTree binary
            when binary.getKind() == Tree.Kind.PLUS -> {
                String left = constant(new TreePath(path, binary.getLeftOperand()));
                String right = constant(new TreePath(path, binary.getRightOperand()));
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
