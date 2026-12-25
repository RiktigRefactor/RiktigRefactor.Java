package io.github.riktigrefactor.java.extractconstant;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Place;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.DynamicAccess;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.SerialVersion;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.analysis.TypeNames;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;

/**
 * Moves a selected number, character, boolean or string literal to a new {@code static final} field at the top of the
 * innermost class that contains it, and names the field in place of the literal, and of any other occurrence that the
 * caller names.
 */
public final class ExtractConstant {
    private ExtractConstant() {}

    public static Outcome run(
            Map<String, String> sources, String file, int start, int end, String name, List<Place> additional) {
        return run(sources, file, start, end, name, additional, false);
    }

    /** The deliberately naive Extract Constant: no precondition checks and no verification. */
    public static Outcome runNaive(
            Map<String, String> sources, String file, int start, int end, String name, List<Place> additional) {
        return run(sources, file, start, end, name, additional, true);
    }

    private static Outcome run(
            Map<String, String> sources,
            String file,
            int start,
            int end,
            String name,
            List<Place> additional,
            boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        if (naive) {
            return extract(compilation, file, start, end, name, additional, true, TypeNames.qualified(compilation));
        }
        return TypeNames.shortestThat(
                compilation,
                Outcome.Success.class::isInstance,
                names -> extract(compilation, file, start, end, name, additional, false, names));
    }

    private static Outcome extract(
            Compilation compilation,
            String file,
            int start,
            int end,
            String name,
            List<Place> additional,
            boolean naive,
            TypeNames typeNames) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = compilation.sources.get(file);
        TreePath literal = literalAt(compilation, file, start, end);
        if (literal == null) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION, "The selection is not exactly one literal.", file, start, end);
        }
        if (!naive) {
            Outcome refusal = check(compilation, literal, name, file, start, end);
            if (refusal != null) {
                return refusal;
            }
        }
        List<TreePath> literals = new ArrayList<>(List.of(literal));
        Set<Integer> starts = new HashSet<>(Set.of(start));
        List<TextEdit> replacements = new ArrayList<>(List.of(new TextEdit(file, start, end, name)));
        for (Place place : additional) {
            if (!place.file().equals(file)) {
                return refuse(
                        RefusalCodes.TARGET_NOT_SUPPORTED,
                        "An additional occurrence is in another file than the selection.",
                        place.file(),
                        place.start(),
                        place.end());
            }
            TreePath other = literalAt(compilation, file, place.start(), place.end());
            if (other == null
                    || (!naive && !text.substring(place.start(), place.end()).equals(text.substring(start, end)))) {
                return refuse(
                        RefusalCodes.INVALID_SELECTION,
                        "An additional occurrence is not a literal written the same as the selection.",
                        file,
                        place.start(),
                        place.end());
            }
            if (!starts.add(place.start())) {
                return refuse(
                        RefusalCodes.INVALID_SELECTION,
                        "The same occurrence is given twice.",
                        file,
                        place.start(),
                        place.end());
            }
            if (!naive) {
                Outcome refusal = check(compilation, other, name, file, place.start(), place.end());
                if (refusal != null) {
                    return refusal;
                }
            }
            literals.add(other);
            replacements.add(new TextEdit(file, place.start(), place.end(), name));
        }
        TreePath classPath = literal;
        while (classPath != null && !(classPath.getLeaf() instanceof ClassTree && holdsAll(classPath, literals))) {
            classPath = classPath.getParentPath();
        }
        if (classPath == null || (!naive && ((ClassTree) classPath.getLeaf()).getKind() == Tree.Kind.ENUM)) {
            return refuse(
                    RefusalCodes.TARGET_NOT_SUPPORTED,
                    "No class that can take the constant holds every occurrence.",
                    file,
                    start,
                    end);
        }
        ClassTree enclosing = (ClassTree) classPath.getLeaf();
        long classStart = compilation.start(unit, enclosing);
        long insertAt = -1;
        for (Tree member : enclosing.getMembers()) {
            long memberStart = compilation.start(unit, member);
            if (memberStart > classStart && compilation.end(unit, member) > memberStart) {
                insertAt = memberStart;
                break;
            }
        }
        if (insertAt < 0) {
            return refuse(
                    RefusalCodes.TARGET_NOT_SUPPORTED,
                    "The class has no member to put the constant before.",
                    file,
                    start,
                    end);
        }
        int lineStart = text.lastIndexOf('\n', (int) insertAt - 1) + 1;
        String indentation = text.substring(lineStart, (int) insertAt);
        if (!indentation.isBlank()) {
            return refuse(
                    RefusalCodes.TARGET_NOT_SUPPORTED,
                    "The first member of the class shares its line with other code.",
                    file,
                    start,
                    end);
        }
        TypeMirror type = compilation.trees.getTypeMirror(literal);
        String typeName = typeNames.of(type, file, classPath);
        // A private static field is not part of a computed serialVersionUID; any other field is.
        String access = !naive
                        && compilation.trees.getElement(classPath) instanceof TypeElement classElement
                        && SerialVersion.isComputedFor(compilation, classElement)
                ? "private "
                : "";
        String declaration = indentation + access + "static final " + typeName + " " + name + " = "
                + text.substring(start, end) + ";\n\n";
        List<TextEdit> edits = new ArrayList<>(List.of(TextEdit.insert(file, lineStart, declaration)));
        edits.addAll(replacements);
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                Bindings.Binding::binding);
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        if (!hasTheType(verification.edited, name, type, compilation)) {
            return refuse(
                    RefusalCodes.BINDING_WOULD_CHANGE,
                    "The constant would not have the type of the literal, " + type + ".",
                    file,
                    start,
                    end);
        }
        return Results.success(compilation, edits);
    }

    /** Nothing else in the workspace has the name of the constant. */
    private static boolean hasTheType(Compilation edited, String name, TypeMirror type, Compilation original) {
        boolean[] isRight = new boolean[1];
        for (CompilationUnitTree unit : edited.unitsByFile.values()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitVariable(VariableTree variable, Void unused) {
                    if (variable.getName().contentEquals(name)
                            && edited.trees.getElement(getCurrentPath()) instanceof VariableElement constant) {
                        isRight[0] = TypeNames.isDeclaredAs(type, original, constant, edited);
                    }
                    return super.visitVariable(variable, unused);
                }
            }.scan(new TreePath(unit), null);
        }
        return isRight[0];
    }

    private static boolean holdsAll(TreePath classPath, List<TreePath> literals) {
        return literals.stream().allMatch(literal -> {
            for (TreePath p = literal; p != null; p = p.getParentPath()) {
                if (p.getLeaf() == classPath.getLeaf()) {
                    return true;
                }
            }
            return false;
        });
    }

    private static TreePath literalAt(Compilation compilation, String file, int start, int end) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        if (unit == null || start < 0 || end > compilation.sources.get(file).length() || start >= end) {
            return null;
        }
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree == null) {
                    return null;
                }
                long s = compilation.start(unit, tree);
                long e = compilation.end(unit, tree);
                if (s > start || e < end) {
                    return null;
                }
                if (s == start && e == end && tree instanceof LiteralTree) {
                    found[0] = new TreePath(getCurrentPath(), tree);
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        return found[0];
    }

    private static Outcome check(
            Compilation compilation, TreePath literal, String name, String file, int start, int end) {
        LiteralTree tree = (LiteralTree) literal.getLeaf();
        if (tree.getKind() == Tree.Kind.NULL_LITERAL) {
            return refuse(
                    RefusalCodes.TYPE_NOT_NAMEABLE,
                    "The null literal has no type to give a constant.",
                    file,
                    start,
                    end);
        }
        TypeMirror type = compilation.trees.getTypeMirror(literal);
        boolean isString = "java.lang.String".equals(type.toString());
        if (!(type.getKind().isPrimitive() && type.getKind() != TypeKind.VOID) && !isString) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "Only number, character, boolean and string literals can be extracted.",
                    file,
                    start,
                    end);
        }
        if (!SourceVersion.isIdentifier(name) || SourceVersion.isKeyword(name) || "var".equals(name)) {
            return refuse(
                    RefusalCodes.INVALID_IDENTIFIER,
                    "'" + name + "' is not a valid name for a constant.",
                    file,
                    start,
                    end);
        }
        if (Names.mayClashWithGeneratedName(name)) {
            return refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The compiler uses `$` in the names it generates, which '" + name + "' could clash with.",
                    file,
                    start,
                    end);
        }
        if (Names.LOOKED_UP_BY_THE_RUNTIME.contains(name)) {
            return refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The Java runtime finds fields named '" + name + "' by name.",
                    file,
                    start,
                    end);
        }
        Outcome dynamicAccess = DynamicAccess.refusal(compilation, Set.of(name));
        if (dynamicAccess != null) {
            return dynamicAccess;
        }
        for (var tokens : compilation.tokensByFile.values()) {
            for (Token token : tokens) {
                if (token.kind() == Token.Kind.IDENTIFIER && token.text().equals(name)) {
                    return refuse(
                            RefusalCodes.CONFLICTING_DECLARATION,
                            "The name '" + name + "' is already used in the workspace.",
                            file,
                            start,
                            end);
                }
            }
        }
        for (TreePath p = literal.getParentPath(); p != null; p = p.getParentPath()) {
            if (p.getLeaf() instanceof AnnotationTree) {
                return refuse(RefusalCodes.INVALID_SELECTION, "The literal is in an annotation.", file, start, end);
            }
            if (p.getLeaf() instanceof ClassTree klass) {
                if (klass.getKind() == Tree.Kind.ENUM) {
                    return refuse(
                            RefusalCodes.TARGET_NOT_SUPPORTED,
                            "Extracting into an enum is not supported.",
                            file,
                            start,
                            end);
                }
                break;
            }
        }
        Tree parent = literal.getParentPath().getLeaf();
        if (parent instanceof ExpressionStatementTree) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The literal is a whole statement.", file, start, end);
        }
        if (parent instanceof UnaryTree
                || parent instanceof BinaryTree
                || parent instanceof ParenthesizedTree
                || parent instanceof TypeCastTree
                || parent instanceof ConditionalExpressionTree) {
            if (onlyLiterals(parent)) {
                return refuse(
                        RefusalCodes.CONSTANT_EXPRESSION,
                        "The literal is part of a larger expression made only of literals, which the compiler may compute once.",
                        file,
                        start,
                        end);
            }
        }
        return null;
    }

    private static boolean onlyLiterals(Tree tree) {
        boolean[] other = new boolean[1];
        new com.sun.source.util.TreeScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(com.sun.source.tree.IdentifierTree node, Void unused) {
                other[0] = true;
                return null;
            }

            @Override
            public Void visitMethodInvocation(com.sun.source.tree.MethodInvocationTree node, Void unused) {
                other[0] = true;
                return null;
            }

            @Override
            public Void visitMemberSelect(com.sun.source.tree.MemberSelectTree node, Void unused) {
                other[0] = true;
                return null;
            }
        }.scan(tree, null);
        return !other[0];
    }

    private static Outcome refuse(String code, String message, String file, int start, int end) {
        return Outcome.refuse(code, message, file, start, end);
    }
}
