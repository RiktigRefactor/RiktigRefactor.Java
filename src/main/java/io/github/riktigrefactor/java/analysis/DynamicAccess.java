package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.VariableElement;

/**
 * Code that reaches a declaration by spelling its name in a string: an argument of one of the JDK's reflective lookups,
 * or of an annotation, which a framework can resolve. Names computed at run time are not detected.
 */
public final class DynamicAccess {
    private static final Set<String> REFLECTIVE_METHODS = Set.of(
            "forName",
            "loadClass",
            "getMethod",
            "getDeclaredMethod",
            "getField",
            "getDeclaredField",
            "findStatic",
            "findVirtual",
            "findSpecial",
            "findGetter",
            "findSetter",
            "findStaticGetter",
            "findStaticSetter",
            "findVarHandle",
            "findStaticVarHandle",
            "findClass",
            "newUpdater",
            "getProperty",
            "create");

    private DynamicAccess() {}

    public record Use(String file, int start, int end, String name) {}

    /** The strings that spell one of the names where something may look a declaration up by it. */
    public static List<Use> of(Compilation compilation, Set<String> names) {
        List<Use> uses = new ArrayList<>();
        for (var entry : compilation.unitsByFile.entrySet()) {
            var unit = entry.getValue();
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
                    if (isReflective(compilation.trees.getElement(getCurrentPath()))) {
                        call.getArguments().forEach(this::find);
                    }
                    return super.visitMethodInvocation(call, unused);
                }

                @Override
                public Void visitNewClass(NewClassTree creation, Void unused) {
                    Element constructor = compilation.trees.getElement(getCurrentPath());
                    if (constructor != null
                            && constructor.getEnclosingElement().toString().startsWith("java.beans.")) {
                        creation.getArguments().forEach(this::find);
                    }
                    return super.visitNewClass(creation, unused);
                }

                @Override
                public Void visitAnnotation(AnnotationTree annotation, Void unused) {
                    Element type = compilation.trees.getElement(
                            new TreePath(getCurrentPath(), annotation.getAnnotationType()));
                    if (type != null && !type.toString().startsWith("java.lang.")) {
                        annotation.getArguments().forEach(this::find);
                    }
                    return super.visitAnnotation(annotation, unused);
                }

                private void find(ExpressionTree argument) {
                    new TreeScanner<Void, Void>() {
                        @Override
                        public Void scan(Tree tree, Void unused) {
                            if (tree == null) {
                                return null;
                            }
                            Object value = tree instanceof LiteralTree literal
                                    ? literal.getValue()
                                    : compilation.trees.getElement(TreePath.getPath(unit, tree))
                                                    instanceof VariableElement variable
                                            ? variable.getConstantValue()
                                            : null;
                            if (value instanceof String text) {
                                names.stream()
                                        .filter(name -> text.equals(name) || text.endsWith("#" + name))
                                        .findFirst()
                                        .ifPresent(name -> uses.add(new Use(
                                                entry.getKey(),
                                                (int) compilation.start(unit, tree),
                                                (int) compilation.end(unit, tree),
                                                name)));
                                return null;
                            }
                            return super.scan(tree, unused);
                        }
                    }.scan(argument, null);
                }
            }.scan(new TreePath(unit), null);
        }
        return uses;
    }

    private static boolean isReflective(Element method) {
        if (method == null
                || !REFLECTIVE_METHODS.contains(method.getSimpleName().toString())) {
            return false;
        }
        String owner = method.getEnclosingElement().toString();
        return owner.startsWith("java.");
    }

    /** The refusal of a change to a declaration that code may look up by one of the names, or null. */
    public static Outcome refusal(Compilation compilation, Set<String> names) {
        List<Use> uses = of(compilation, names);
        if (uses.isEmpty()) {
            return null;
        }
        Use use = uses.getFirst();
        return Outcome.refuse(
                RefusalCodes.DYNAMIC_ACCESS,
                "This string may be used to look up '" + use.name() + "' by name, which the change would affect.",
                use.file(),
                use.start(),
                use.end());
    }
}
