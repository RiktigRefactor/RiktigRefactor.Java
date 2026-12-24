package io.github.riktigrefactor.java.replaceduplicate;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.riktigrefactor.java.analysis.Compilation;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;

/**
 * Compares two method declarations part by part: every part that the compiler's tree interfaces have must be the same,
 * whichever Java version adds it, and names must stand for the same declaration, or for corresponding declarations
 * inside the two methods.
 */
final class SameCode {
    private static final Map<Class<?>, List<Method>> PARTS = new ConcurrentHashMap<>();

    private final Compilation compilation;
    private final ExecutableElement keep;
    private final ExecutableElement duplicate;
    private final Map<Element, Element> correspondingInKeep = new HashMap<>();
    private final Set<Element> matchedInKeep = new HashSet<>();

    private SameCode(Compilation compilation, ExecutableElement keep, ExecutableElement duplicate) {
        this.compilation = compilation;
        this.keep = keep;
        this.duplicate = duplicate;
        match(duplicate, keep);
    }

    /** Null when the methods are the same but for their own name and the names of what they declare. */
    static String difference(Compilation compilation, ExecutableElement keep, ExecutableElement duplicate) {
        return new SameCode(compilation, keep, duplicate)
                .difference(compilation.trees.getPath(duplicate), compilation.trees.getPath(keep));
    }

    private boolean match(Element inDuplicate, Element inKeep) {
        Element known = correspondingInKeep.get(inDuplicate);
        if (known != null) {
            return known.equals(inKeep);
        }
        correspondingInKeep.put(inDuplicate, inKeep);
        return matchedInKeep.add(inKeep);
    }

    private String difference(TreePath a, TreePath b) {
        Tree inDuplicate = a.getLeaf();
        Tree inKeep = b.getLeaf();
        if (inDuplicate.getKind() != inKeep.getKind()) {
            return "The bodies are not identical after binding.";
        }
        if (inDuplicate instanceof ClassTree) {
            return "A body has a class, which is not compared.";
        }
        boolean makesAFunctionObject =
                inDuplicate instanceof LambdaExpressionTree || inDuplicate instanceof MemberReferenceTree;
        if (makesAFunctionObject && !isGivenToAStreamOrOptional(a)) {
            return "A body has a lambda or a method reference, which each place in the code makes an object of its own for.";
        }
        Element element = compilation.trees.getElement(a);
        Element other = compilation.trees.getElement(b);
        boolean isNameOfAnElement = element != null && other != null;
        if ((element == null) != (other == null) || isNameOfAnElement && !isSame(element, other)) {
            return "The bodies are not identical after binding.";
        }
        if (inDuplicate instanceof ExpressionTree && !typeOf(a).equals(typeOf(b))) {
            return "An expression has another type.";
        }
        for (Method part : partsOf(inDuplicate)) {
            String difference = difference(a, valueOf(part, inDuplicate), b, valueOf(part, inKeep), isNameOfAnElement);
            if (difference != null) {
                return difference;
            }
        }
        return null;
    }

    private String difference(TreePath a, Object partOfA, TreePath b, Object partOfB, boolean isNameOfAnElement) {
        if (partOfA instanceof Tree inDuplicate && partOfB instanceof Tree inKeep) {
            return difference(new TreePath(a, inDuplicate), new TreePath(b, inKeep));
        }
        if (partOfA instanceof List<?> inDuplicate && partOfB instanceof List<?> inKeep) {
            if (inDuplicate.size() != inKeep.size()) {
                return "The bodies are not identical after binding.";
            }
            for (int i = 0; i < inDuplicate.size(); i++) {
                String difference = difference(a, inDuplicate.get(i), b, inKeep.get(i), isNameOfAnElement);
                if (difference != null) {
                    return difference;
                }
            }
            return null;
        }
        if (partOfA instanceof Name && partOfB instanceof Name && isNameOfAnElement) {
            // What the names stand for is the same, however it is spelled.
            return null;
        }
        // Everything else a tree holds is a value: a name such as a label, a literal, an enum constant or a flag.
        return Objects.equals(partOfA, partOfB) ? null : "The bodies are not identical after binding.";
    }

    /** Streams and optionals call the functions that they are given, and show them to nobody. */
    private boolean isGivenToAStreamOrOptional(TreePath function) {
        TreePath parent = function.getParentPath();
        if (!(parent.getLeaf() instanceof MethodInvocationTree)
                || !(compilation.trees.getElement(parent) instanceof ExecutableElement method)) {
            return false;
        }
        Element owner = method.getEnclosingElement();
        TypeElement stream = compilation.elements.getTypeElement("java.util.stream.BaseStream");
        return owner.toString().startsWith("java.util.Optional")
                || owner.toString().startsWith("java.util.stream.")
                        && compilation.types.isSubtype(
                                compilation.types.erasure(owner.asType()), compilation.types.erasure(stream.asType()));
    }

    private String typeOf(TreePath path) {
        return String.valueOf(compilation.trees.getTypeMirror(path)).replaceAll("capture#\\d+", "capture#");
    }

    private static List<Method> partsOf(Tree tree) {
        return PARTS.computeIfAbsent(tree.getClass(), type -> {
            Map<String, Method> parts = new TreeMap<>();
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                for (Class<?> implemented : c.getInterfaces()) {
                    for (Method method : implemented.getMethods()) {
                        if (Tree.class.isAssignableFrom(method.getDeclaringClass())
                                && method.getParameterCount() == 0
                                && !"getKind".equals(method.getName())) {
                            parts.putIfAbsent(method.getName(), method);
                        }
                    }
                }
            }
            return List.copyOf(parts.values());
        });
    }

    private static Object valueOf(Method part, Tree tree) {
        try {
            return part.invoke(tree);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean isSame(Element inDuplicate, Element inKeep) {
        boolean isDeclaredInside = isInside(inDuplicate, duplicate);
        if (isDeclaredInside != isInside(inKeep, keep)) {
            return false;
        }
        return isDeclaredInside
                ? inDuplicate.getKind() == inKeep.getKind() && match(inDuplicate, inKeep)
                : inDuplicate.equals(inKeep);
    }

    private static boolean isInside(Element element, ExecutableElement method) {
        for (Element e = element; e != null; e = e.getEnclosingElement()) {
            if (e.equals(method)) {
                return true;
            }
        }
        return false;
    }
}
