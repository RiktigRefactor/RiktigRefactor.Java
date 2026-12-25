package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.lang.model.element.Element;
import javax.lang.model.type.TypeMirror;

/**
 * What the names and expressions in a stretch of code mean, in a form that is equal for a copy of the code that means
 * the same. It checks code that an edit writes as new text, which {@link Verification} does not compare.
 */
public final class CopiedCode {
    private final Compilation compilation;
    private final Bindings bindings;
    private final Predicate<Element> isCopiedDeclaration;
    private final Map<Element, Element> replacements;

    private CopiedCode(
            Compilation compilation,
            Bindings bindings,
            Predicate<Element> isCopiedDeclaration,
            Map<Element, Element> replacements) {
        this.replacements = replacements;
        this.compilation = compilation;
        this.bindings = bindings;
        this.isCopiedDeclaration = isCopiedDeclaration;
    }

    /** The code before the edits; {@code isCopiedDeclaration} tells what the edits declare again with the copy. */
    public static CopiedCode original(Compilation original, Predicate<Element> isCopiedDeclaration) {
        return original(original, isCopiedDeclaration, Map.of());
    }

    /**
     * The code before the edits.
     *
     * @param isCopiedDeclaration tells what the edits declare again with the copy
     * @param replacements what the copy uses in place of declarations of the original
     */
    public static CopiedCode original(
            Compilation original, Predicate<Element> isCopiedDeclaration, Map<Element, Element> replacements) {
        return new CopiedCode(original, Bindings.of(original, Map.of()), isCopiedDeclaration, replacements);
    }

    /** The code after the edits. */
    public static CopiedCode edited(Verification verification) {
        Bindings bindings = Bindings.of(verification.edited, verification.editsByFile);
        return new CopiedCode(
                verification.edited, bindings, e -> bindings.elementKey(e).startsWith("inserted "), Map.of());
    }

    /** The meaning of every tree that lies in [start, end) of the file. */
    public List<String> meaningOf(String file, long start, long end) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        List<String> meaning = new ArrayList<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null
                        && start <= compilation.start(unit, tree)
                        && compilation.end(unit, tree) >= 0
                        && compilation.end(unit, tree) <= end) {
                    TreePath path = new TreePath(getCurrentPath(), tree);
                    Element element = compilation.trees.getElement(path);
                    TypeMirror type = tree instanceof ExpressionTree ? compilation.trees.getTypeMirror(path) : null;
                    meaning.add(tree.getKind()
                            + " " + (element == null ? "" : key(element))
                            + " : " + (type == null ? "" : Bindings.normalize(TypeText.withoutAnnotations(type))));
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        return meaning;
    }

    private String key(Element element) {
        if (replacements.containsKey(element)) {
            return bindings.elementKey(replacements.get(element));
        }
        if (isCopiedDeclaration.test(element)) {
            // A parameter of a method becomes a local where the method's body is copied.
            String kind = element.getKind().name().replace("LOCAL_VARIABLE", "PARAMETER");
            return "copied " + kind + " " + element.getSimpleName();
        }
        boolean isImplicit = compilation.pathTo(element) == null;
        if (isImplicit && element.getEnclosingElement() != null) {
            return element.getKind() + " " + key(element.getEnclosingElement()) + "#" + element;
        }
        return bindings.elementKey(element);
    }
}
