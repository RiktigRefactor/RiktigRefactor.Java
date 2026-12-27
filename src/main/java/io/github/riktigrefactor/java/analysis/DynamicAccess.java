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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.VariableElement;

/**
 * Code that reaches a declaration by spelling its name in a string: an argument of one of the JDK's lookups by name, or
 * of an annotation that no library declares, or a full name in what any other call of the JDK gets. This is the one table of such lookups, for every refactoring. Names computed at
 * run time are not detected, and neither are those in strings that a library gets.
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

    /** Methods that find a file on the class path, which can be the class file of a type of the program. */
    private static final Set<String> RESOURCE_METHODS = Set.of(
            "findResource",
            "findResources",
            "getResource",
            "getResourceAsStream",
            "getResources",
            "getSystemResource",
            "getSystemResourceAsStream",
            "getSystemResources",
            "resources");

    /** Types whose methods and constructors all take the names of members, or of properties made from them. */
    private static final List<String> OWNERS_THAT_TAKE_NAMES = List.of(
            "java.beans.",
            "javax.management.",
            "java.io.ObjectInputStream.GetField",
            "java.io.ObjectOutputStream.PutField",
            "java.io.ObjectStreamField");

    private static final Pattern ACCESSOR = Pattern.compile("(?:get|set|is)(\\p{Lu}.*)");

    private DynamicAccess() {}

    public record Use(String file, int start, int end, String name) {}

    /**
     * The names that strings can spell.
     *
     * @param simple names of members and types
     * @param qualified full names of types, which the full names of the types nested in them start with
     * @param owners full names of the types that have the members
     */
    public record Names(Set<String> simple, Set<String> qualified, Set<String> owners) {
        public Names(Set<String> simple, Set<String> qualified) {
            this(simple, qualified, Set.of());
        }

        /** What texts that go to one call name together: a type in full, or a member along with its type. */
        private String namedIn(Collection<String> texts) {
            for (String text : texts) {
                for (String type : qualified) {
                    if (hasFullName(text, type)) {
                        return type;
                    }
                }
            }
            boolean haveAnOwner =
                    texts.stream().anyMatch(text -> owners.stream().anyMatch(o -> hasFullName(text, o)));
            return haveAnOwner
                    ? simple.stream()
                            .filter(member -> texts.stream().anyMatch(text -> hasWord(text, member)))
                            .findFirst()
                            .orElse(null)
                    : null;
        }

        /** The name of a class without a package around it is also an ordinary word, so it has to be the whole text. */
        private static boolean hasFullName(String text, String name) {
            return name.contains(".") || name.contains("$") ? hasWord(text.replace('/', '.'), name) : text.equals(name);
        }

        /** Whether the text has the name with nothing around it that would make it part of a longer one. */
        private static boolean hasWord(String text, String name) {
            for (int at = text.indexOf(name); at >= 0; at = text.indexOf(name, at + 1)) {
                int end = at + name.length();
                boolean starts = at == 0 || !Character.isJavaIdentifierPart(text.charAt(at - 1));
                // The binary name of a nested type goes on with a $.
                boolean ends = end == text.length()
                        || text.charAt(end) == '$'
                        || !Character.isJavaIdentifierPart(text.charAt(end));
                if (starts && ends) {
                    return true;
                }
            }
            return false;
        }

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

        /** A bundle is also found by the name of its base, as Texts_de is by Texts. */
        private String bundleFoundBy(String baseName) {
            return qualified.stream()
                    .filter(name -> name.startsWith(baseName + "_"))
                    .findFirst()
                    .orElseGet(() -> spelledBy(baseName, false));
        }

        /** The type whose class file, or that of a type nested in it, has this path, which can be a relative one. */
        private String classFileAt(String path) {
            if (!path.endsWith(".class")) {
                return null;
            }
            String type = path.substring(path.startsWith("/") ? 1 : 0, path.length() - ".class".length())
                    .replace('/', '.');
            for (int end = type.length(); end > 0; end = type.lastIndexOf('$', end - 1)) {
                String outer = type.substring(0, end);
                for (String name : qualified) {
                    if (name.equals(outer) || name.endsWith("." + outer)) {
                        return name;
                    }
                }
            }
            return null;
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
                        Function<String, String> nameIn = method.getSimpleName().contentEquals("getBundle")
                                ? names::bundleFoundBy
                                : text -> names.spelledBy(text, takesNames(method));
                        call.getArguments().forEach(argument -> find(argument, nameIn));
                    } else if (findsAResource(method)) {
                        call.getArguments().forEach(argument -> find(argument, names::classFileAt));
                    }
                    findInCallOfTheJdk(method, call.getArguments());
                    return super.visitMethodInvocation(call, unused);
                }

                @Override
                public Void visitNewClass(NewClassTree creation, Void unused) {
                    Element constructor = compilation.trees.getElement(getCurrentPath());
                    if (constructor != null && takesNames(constructor)) {
                        creation.getArguments()
                                .forEach(argument -> find(argument, text -> names.spelledBy(text, true)));
                    }
                    findInCallOfTheJdk(constructor, creation.getArguments());
                    return super.visitNewClass(creation, unused);
                }

                @Override
                public Void visitAnnotation(AnnotationTree annotation, Void unused) {
                    Element type = compilation.trees.getElement(
                            new TreePath(getCurrentPath(), annotation.getAnnotationType()));
                    if (type != null
                            && !type.toString().startsWith("java.lang.")
                            && !Libraries.isOfALibrary(compilation, type)) {
                        // Such as java.beans.ConstructorProperties, whose names are those of properties.
                        boolean namesProperties = isNamedAsOneThatTakesNames(type.toString());
                        annotation
                                .getArguments()
                                .forEach(argument -> find(argument, text -> names.spelledBy(text, namesProperties)));
                    }
                    return super.visitAnnotation(annotation, unused);
                }

                /** Whatever the JDK does with a text that has a full name, but for calls known to show or store it. */
                private void findInCallOfTheJdk(Element called, List<? extends ExpressionTree> arguments) {
                    if (called == null || !TextCalls.mayLookUpWhatItGets(compilation, called)) {
                        return;
                    }
                    Map<ExpressionTree, String> texts = new LinkedHashMap<>();
                    TextsOf textsOf = new TextsOf(compilation, texts);
                    arguments.forEach(argument -> textsOf.add(new TreePath(getCurrentPath(), argument)));
                    String name = names.namedIn(texts.values());
                    if (name != null) {
                        ExpressionTree place = arguments.getFirst();
                        uses.add(new Use(
                                entry.getKey(),
                                (int) compilation.start(unit, place),
                                (int) compilation.end(unit, arguments.getLast()),
                                name));
                    }
                }

                private void find(ExpressionTree argument, Function<String, String> nameIn) {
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
                                String name = nameIn.apply(text);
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

    static boolean isReflective(Element method) {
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
        return isNamedAsOneThatTakesNames(
                methodOrConstructor.getEnclosingElement().toString());
    }

    private static boolean isNamedAsOneThatTakesNames(String type) {
        return OWNERS_THAT_TAKE_NAMES.stream().anyMatch(type::startsWith);
    }

    private static boolean findsAResource(Element method) {
        return method != null
                && RESOURCE_METHODS.contains(method.getSimpleName().toString())
                && method.getEnclosingElement().toString().startsWith("java.");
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
