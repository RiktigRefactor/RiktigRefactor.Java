package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.TreePath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;

/**
 * Writes the names of types where new code names them. A type of another package gets its simple name where that means
 * it, or can with an import, and its full name elsewhere.
 *
 * <p>Another declaration can take a simple name, or an import can take one that other code uses, in ways that this
 * does not look for. So the result has to be checked, and written with full names when it is wrong.
 */
public final class TypeNames {
    private final Compilation compilation;
    private final boolean shortens;
    private final Map<String, Set<String>> importsByFile = new TreeMap<>();
    private boolean hasShortened;

    private TypeNames(Compilation compilation, boolean shortens) {
        this.compilation = compilation;
        this.shortens = shortens;
    }

    public static TypeNames shortened(Compilation compilation) {
        return new TypeNames(compilation, true);
    }

    public static TypeNames qualified(Compilation compilation) {
        return new TypeNames(compilation, false);
    }

    /** What the refactoring gives with short names, or with full names when it refuses that and they can matter. */
    public static <T> T shortestThat(
            Compilation compilation, Predicate<T> isRight, Function<TypeNames, T> refactoring) {
        TypeNames names = shortened(compilation);
        T result = refactoring.apply(names);
        return isRight.test(result) || !names.hasShortened ? result : refactoring.apply(qualified(compilation));
    }

    /** The name of a class for code anywhere in the file, or null for an anonymous one. */
    public String of(TypeElement type, String file) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        TreePath firstClass = unit.getTypeDecls().stream()
                .filter(ClassTree.class::isInstance)
                .findFirst()
                .map(tree -> new TreePath(new TreePath(unit), tree))
                .orElse(null);
        String fromItsPackage = new Support(compilation).typeReference(type, file);
        return !shortens || firstClass == null || fromItsPackage == null || isInThePackageOf(type, file)
                ? fromItsPackage
                : of(type, file, firstClass);
    }

    private boolean isInThePackageOf(TypeElement type, String file) {
        var itsPackage = compilation.unitsByFile.get(file).getPackageName();
        return Support.packageOf(type).equals(itsPackage == null ? "" : itsPackage.toString());
    }

    private String of(TypeElement type, String file, TreePath place) {
        String simple = type.getSimpleName().toString();
        TypeElement visible = visible(simple, place);
        if (type.equals(visible) || type.getNestingKind() == NestingKind.LOCAL) {
            hasShortened = true;
            return simple;
        }
        if (type.getEnclosingElement() instanceof TypeElement outer) {
            return of(outer, file, place) + "." + simple;
        }
        String full = type.getQualifiedName().toString();
        if (visible != null
                || isInThePackageOf(type, file)
                || Support.packageOf(type).isEmpty()) {
            return full;
        }
        hasShortened = true;
        importsByFile.computeIfAbsent(file, f -> new TreeSet<>()).add(full);
        return simple;
    }

    /** The type as the new code at the place can write it. */
    public String of(TypeMirror type, String file, TreePath place) {
        if (!shortens || !type.getAnnotationMirrors().isEmpty()) {
            return type.toString();
        }
        return switch (type) {
            case ArrayType array -> of(array.getComponentType(), file, place) + "[]";
            case DeclaredType declared -> {
                TypeElement element = (TypeElement) declared.asElement();
                String name = declared.getEnclosingType().getKind() == TypeKind.DECLARED
                                && !((DeclaredType) declared.getEnclosingType())
                                        .getTypeArguments()
                                        .isEmpty()
                        ? of(declared.getEnclosingType(), file, place) + "." + element.getSimpleName()
                        : of(element, file, place);
                yield declared.getTypeArguments().isEmpty()
                        ? name
                        : name
                                + declared.getTypeArguments().stream()
                                        .map(argument -> of(argument, file, place))
                                        .collect(Collectors.joining(", ", "<", ">"));
            }
            case WildcardType wildcard -> {
                if (wildcard.getExtendsBound() != null) {
                    yield "? extends " + of(wildcard.getExtendsBound(), file, place);
                }
                yield wildcard.getSuperBound() == null ? "?" : "? super " + of(wildcard.getSuperBound(), file, place);
            }
            default -> type.toString();
        };
    }

    /** The class that the simple name means in the class at the place, or null. */
    private TypeElement visible(String simpleName, TreePath place) {
        var factory = compilation.trees.getDocTreeFactory();
        // The compiler looks up a name that a documentation comment refers to as code there would.
        DocTreePath comment = new DocTreePath(place, factory.newDocCommentTree(List.of(), List.of()));
        return compilation.trees.getElement(new DocTreePath(comment, factory.newReferenceTree(simpleName)))
                        instanceof TypeElement type
                ? type
                : null;
    }

    /** The edits that add the imports for the names given so far. */
    public List<TextEdit> imports() {
        List<TextEdit> edits = new ArrayList<>();
        importsByFile.forEach((file, names) -> addImports(file, names, edits));
        return edits;
    }

    /** Each goes after the import that comes before it in the alphabet. */
    private void addImports(String file, Set<String> names, List<TextEdit> edits) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = compilation.sources.get(file);
        List<? extends ImportTree> imports = unit.getImports().stream()
                .filter(importTree -> !importTree.isStatic())
                .toList();
        Map<Integer, StringBuilder> texts = new TreeMap<>();
        for (String name : names) {
            ImportTree before = null;
            for (ImportTree each : imports) {
                if (each.getQualifiedIdentifier().toString().compareTo(name) < 0) {
                    before = each;
                }
            }
            int at;
            if (before != null) {
                at = afterLine(text, compilation.end(unit, before));
            } else if (!unit.getImports().isEmpty()) {
                at = lineStart(
                        text, compilation.start(unit, (imports.isEmpty() ? unit.getImports() : imports).getFirst()));
            } else if (unit.getPackage() != null) {
                at = afterLine(text, compilation.end(unit, unit.getPackage()));
            } else {
                at = 0;
            }
            texts.computeIfAbsent(at, a -> new StringBuilder())
                    .append("import ")
                    .append(name)
                    .append(";\n");
        }
        texts.forEach((at, added) -> {
            boolean isTheFirst = unit.getImports().isEmpty();
            boolean endsItsLine = at == 0 || text.charAt(at - 1) == '\n';
            edits.add(TextEdit.insert(
                    file,
                    at,
                    (endsItsLine ? "" : "\n")
                            + (isTheFirst && unit.getPackage() != null ? "\n" : "")
                            + added
                            + (isTheFirst && unit.getPackage() == null || imports.isEmpty() && !isTheFirst
                                    ? "\n"
                                    : "")));
        });
    }

    private static int afterLine(String text, long end) {
        int lineEnd = text.indexOf('\n', (int) end);
        String rest =
                text.substring((int) end, lineEnd < 0 ? text.length() : lineEnd).strip();
        // Other code can be on the line.
        return rest.isEmpty() || rest.startsWith("//") ? (lineEnd < 0 ? text.length() : lineEnd + 1) : (int) end;
    }

    private static int lineStart(String text, long start) {
        int line = text.lastIndexOf('\n', (int) start - 1) + 1;
        return text.substring(line, (int) start).isBlank() ? line : (int) start;
    }

    /** The type as written, with the binary name of every class it mentions, so that two classes of one name differ. */
    public static String identity(Compilation compilation, TypeMirror type) {
        StringBuilder identity = new StringBuilder(String.valueOf(type));
        appendClasses(compilation, type, identity);
        return identity.toString();
    }

    private static void appendClasses(Compilation compilation, TypeMirror type, StringBuilder identity) {
        switch (type) {
            case null -> {}
            case ArrayType array -> appendClasses(compilation, array.getComponentType(), identity);
            case DeclaredType declared -> {
                identity.append(" | ").append(compilation.elements.getBinaryName((TypeElement) declared.asElement()));
                declared.getTypeArguments().forEach(a -> appendClasses(compilation, a, identity));
                if (declared.getEnclosingType().getKind() != TypeKind.NONE) {
                    appendClasses(compilation, declared.getEnclosingType(), identity);
                }
            }
            case WildcardType wildcard -> {
                appendClasses(compilation, wildcard.getExtendsBound(), identity);
                appendClasses(compilation, wildcard.getSuperBound(), identity);
            }
            default -> {}
        }
    }

    /** Whether a variable of the result has the type that the compilation before it gave an expression. */
    public static boolean isDeclaredAs(
            TypeMirror type, Compilation before, VariableElement variable, Compilation after) {
        return identity(before, type).equals(identity(after, variable.asType()));
    }
}
