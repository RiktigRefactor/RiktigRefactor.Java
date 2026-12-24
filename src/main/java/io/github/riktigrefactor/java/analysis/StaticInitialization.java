package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;

/** Decides whether anything can tell when a class is initialized. */
public final class StaticInitialization {
    private final Compilation compilation;

    public StaticInitialization(Compilation compilation) {
        this.compilation = compilation;
    }

    /**
     * Null if initializing the type is free of observable effects; otherwise what may be observable. It includes what
     * the type's initialization initializes first (JLS 12.4.1): its superclasses, and their and its own interfaces that
     * have a method with a body.
     */
    public String problem(TypeElement type) {
        String problem = problemOfTheTypeAlone(type);
        if (problem != null || type.getKind().isInterface()) {
            return problem;
        }
        SourceTypes sourceTypes = new SourceTypes(compilation);
        for (TypeElement supertype : sourceTypes.supertypes(type)) {
            boolean isInitializedToo = !supertype.getKind().isInterface() || hasInstanceMethodWithBody(supertype);
            if (isInitializedToo && sourceTypes.isInSource(supertype)) {
                problem = problemOfTheTypeAlone(supertype);
                if (problem != null) {
                    return "initializes " + supertype.getSimpleName() + ", which " + problem;
                }
            }
        }
        return null;
    }

    private static boolean hasInstanceMethodWithBody(TypeElement type) {
        return type.getEnclosedElements().stream()
                .anyMatch(member -> member.getKind() == ElementKind.METHOD
                        && !member.getModifiers().contains(Modifier.ABSTRACT)
                        && !Support.isStatic(member));
    }

    private String problemOfTheTypeAlone(TypeElement type) {
        if (type.getKind() == ElementKind.ENUM) {
            return "creates enum constants";
        }
        TreePath path = compilation.trees.getPath(type);
        if (!(path.getLeaf() instanceof ClassTree classTree)) {
            return "is unknown";
        }
        for (Tree memberTree : classTree.getMembers()) {
            if (memberTree instanceof BlockTree block && block.isStatic()) {
                return "has a static initializer block";
            }
            if (memberTree instanceof VariableTree field && field.getInitializer() != null) {
                TreePath fieldPath = new TreePath(path, field);
                boolean isStatic = Support.isStatic(compilation.trees.getElement(fieldPath));
                if (isStatic && !isFreeOfObservableEffects(new TreePath(fieldPath, field.getInitializer()))) {
                    return "has a static field initializer with possible effects ('" + field.getName() + "')";
                }
            }
        }
        return null;
    }

    /**
     * Conservatively: a constant, a literal, null, an array of such, or creating a java.* object with such arguments.
     */
    public boolean isFreeOfObservableEffects(TreePath path) {
        Tree tree = path.getLeaf();
        if (tree instanceof ExpressionTree expression) {
            Element element = compilation.trees.getElement(path);
            if (element instanceof VariableElement variable && variable.getConstantValue() != null) {
                return true;
            }
            return switch (Support.unparenthesized(expression)) {
                case LiteralTree literal -> true;
                case NewArrayTree array ->
                    array.getInitializers() == null
                            ? array.getDimensions().stream()
                                    .allMatch(d -> isFreeOfObservableEffects(new TreePath(path, d)))
                            : array.getInitializers().stream()
                                    .allMatch(i -> isFreeOfObservableEffects(new TreePath(path, i)));
                case NewClassTree creation ->
                    creation.getClassBody() == null
                            && compilation.trees.getElement(path) instanceof ExecutableElement constructor
                            && Support.packageOf(constructor).startsWith("java.")
                            && creation.getArguments().stream()
                                    .allMatch(a -> isFreeOfObservableEffects(new TreePath(path, a)));
                default -> false;
            };
        }
        return false;
    }
}
