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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.VariableElement;

/**
 * Code that reaches a declaration by spelling its name in a string: an argument of one of the JDK's lookups by name, or
 * of an annotation, which a framework can resolve, or of any method of a library. This is the one table of such lookups,
 * for every refactoring. Names computed at run time are not detected.
 */
public final class DynamicAccess {
    private static final Set<String> REFLECTIVE_METHODS = Set.of(
            "bind",
            "enumConstant",
            "fieldVarHandle",
            "findClass",
            "findGetter",
            "findSetter",
            "findSpecial",
            "findStatic",
            "findStaticGetter",
            "findStaticSetter",
            "findStaticVarHandle",
            "findVarHandle",
            "findVirtual",
            "forName",
            "getBundle",
            "getDeclaredField",
            "getDeclaredMethod",
            "getField",
            "getMethod",
            "loadClass",
            "newUpdater",
            "staticFieldVarHandle");

    /** Types whose methods and constructors all take the names of members, or of properties made from them. */
    private static final List<String> OWNERS_THAT_TAKE_NAMES = List.of(
            "java.beans.",
            "javax.management.",
            "java.io.ObjectInputStream.GetField",
            "java.io.ObjectOutputStream.PutField",
            "java.io.ObjectStreamField");

    /** Libraries whose strings are messages, not names. */
    private static final List<String> LIBRARIES_THAT_PRINT = List.of(
            "org.slf4j.",
            "org.apache.logging.",
            "org.apache.log4j.",
            "org.apache.commons.logging.",
            "ch.qos.logback.",
            "org.junit.",
            "junit.framework.",
            "com.google.common.base.Preconditions",
            "com.google.common.truth.");

    /** Libraries whose strings can be queries or expressions that have names in them. */
    private static final Pattern LIBRARIES_THAT_EVALUATE =
            Pattern.compile("(?:javax|jakarta)\\.(?:persistence|jdo|el)\\..*|org\\.(?:hibernate|springframework|mybatis"
                    + "|jdbi|mvel2|eclipse\\.persistence)\\..*|ognl\\..*|io\\.quarkus\\..*|com\\.jayway\\..*");

    private static final Pattern ACCESSOR = Pattern.compile("(?:get|set|is)(\\p{Lu}.*)");

    private DynamicAccess() {}

    public record Use(String file, int start, int end, String name) {}

    /**
     * The names that strings can spell.
     *
     * @param simple names of members and types
     * @param qualified full names of types, which the full names of the types nested in them start with
     */
    public record Names(Set<String> simple, Set<String> qualified) {
        private String spelledBy(String text, boolean mayBeAProperty) {
            for (String name : simple) {
                if (text.equals(name) || text.endsWith("#" + name)) {
                    return name;
                }
                Matcher accessor = ACCESSOR.matcher(name);
                if (mayBeAProperty && accessor.matches() && text.equalsIgnoreCase(accessor.group(1))) {
                    return name;
                }
            }
            return qualifiedNameIn(text);
        }

        /** A name that is a word in the text, such as in a query. */
        private String usedIn(String text) {
            for (String name : simple) {
                Matcher accessor = ACCESSOR.matcher(name);
                String property = accessor.matches() ? "|" + Pattern.quote(accessor.group(1)) : "";
                if (Pattern.compile(
                                "(?<![\\w$])(?:" + Pattern.quote(name) + property + ")(?![\\w$])",
                                Pattern.CASE_INSENSITIVE)
                        .matcher(text)
                        .find()) {
                    return name;
                }
            }
            return qualified.stream().filter(text::contains).findFirst().orElse(null);
        }

        /** The full name that the text is, or starts with, also as the name of an array class. */
        public String qualifiedNameIn(String text) {
            String type = text.startsWith("[") ? text.replaceFirst("^\\[+L?", "") : text;
            for (String name : qualified) {
                if (type.startsWith(name)
                        && (type.length() == name.length() || "$.;#:".indexOf(type.charAt(name.length())) >= 0)) {
                    return name;
                }
            }
            return null;
        }
    }

    /** The strings that spell one of the names where something may look a declaration up by it. */
    public static List<Use> of(Compilation compilation, Set<String> names) {
        return of(compilation, new Names(names, Set.of()));
    }

    /** The strings that spell one of the names where something may look a declaration up by it. */
    public static List<Use> of(Compilation compilation, Names names) {
        List<Use> uses = new ArrayList<>();
        for (var entry : compilation.unitsByFile.entrySet()) {
            var unit = entry.getValue();
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
                    Element method = compilation.trees.getElement(getCurrentPath());
                    if (isReflective(method)) {
                        call.getArguments().forEach(argument -> find(argument, takesNames(method), false));
                    } else if (mayTakeNames(compilation, method)) {
                        boolean evaluates = evaluates(method);
                        call.getArguments().forEach(argument -> find(argument, true, evaluates));
                    }
                    return super.visitMethodInvocation(call, unused);
                }

                @Override
                public Void visitNewClass(NewClassTree creation, Void unused) {
                    Element constructor = compilation.trees.getElement(getCurrentPath());
                    if (constructor != null && takesNames(constructor)) {
                        creation.getArguments().forEach(argument -> find(argument, true, false));
                    } else if (mayTakeNames(compilation, constructor)) {
                        boolean evaluates = evaluates(constructor);
                        creation.getArguments().forEach(argument -> find(argument, true, evaluates));
                    }
                    return super.visitNewClass(creation, unused);
                }

                @Override
                public Void visitAnnotation(AnnotationTree annotation, Void unused) {
                    Element type = compilation.trees.getElement(
                            new TreePath(getCurrentPath(), annotation.getAnnotationType()));
                    if (type != null && !type.toString().startsWith("java.lang.")) {
                        boolean isOfALibrary = Libraries.isOfALibrary(compilation, type);
                        annotation.getArguments().forEach(argument -> find(argument, isOfALibrary, isOfALibrary));
                    }
                    return super.visitAnnotation(annotation, unused);
                }

                private void find(ExpressionTree argument, boolean mayBeAProperty, boolean mayBeAnExpression) {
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
                                String name = names.spelledBy(text, mayBeAProperty);
                                if (name == null && mayBeAnExpression) {
                                    name = names.usedIn(text);
                                }
                                if (name != null) {
                                    uses.add(new Use(
                                            entry.getKey(),
                                            (int) compilation.start(unit, tree),
                                            (int) compilation.end(unit, tree),
                                            name));
                                }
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

    /** Any library may look a declaration up by a name that it is given, unless it is known not to. */
    private static boolean mayTakeNames(Compilation compilation, Element method) {
        if (method == null || !Libraries.isOfALibrary(compilation, method)) {
            return false;
        }
        String owner = method.getEnclosingElement().toString();
        return LIBRARIES_THAT_PRINT.stream().noneMatch(owner::startsWith);
    }

    private static boolean evaluates(Element method) {
        return LIBRARIES_THAT_EVALUATE
                .matcher(method.getEnclosingElement().toString())
                .matches();
    }

    private static boolean isReflective(Element method) {
        if (method == null) {
            return false;
        }
        String name = method.getSimpleName().toString();
        Element owner = method.getEnclosingElement();
        // Enum.valueOf, and the valueOf that the compiler adds to every enum.
        boolean findsAnEnumConstant = "valueOf".equals(name)
                && (owner.getKind() == ElementKind.ENUM || "java.lang.Enum".equals(owner.toString()));
        return findsAnEnumConstant
                || takesNames(method)
                || REFLECTIVE_METHODS.contains(name) && owner.toString().startsWith("java.");
    }

    private static boolean takesNames(Element methodOrConstructor) {
        String owner = methodOrConstructor.getEnclosingElement().toString();
        return OWNERS_THAT_TAKE_NAMES.stream().anyMatch(owner::startsWith);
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
