package io.github.riktigrefactor.java.commit;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Occurrences;
import io.github.riktigrefactor.java.changecomment.ChangeComment;
import io.github.riktigrefactor.java.inlinevariable.InlineVariable;
import io.github.riktigrefactor.java.removedeadassignment.RemoveDeadAssignment;
import io.github.riktigrefactor.java.replaceduplicate.ReplaceDuplicateMethod;
import io.github.riktigrefactor.java.replaceparameter.ReplaceParameterWithValue;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.function.Predicate;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;

/**
 * Qualified names, without the package, of what a position in the sources refers to. A name describes the definition,
 * wherever the position is: {@code Outer.Inner.member}, or {@code Type.method.local} for a local or parameter.
 */
final class SourceNames {
    private final Compilation compilation;

    SourceNames(Map<String, String> sources) {
        this.compilation = Compilation.analyze(sources);
    }

    String text(String file) {
        return compilation.sources.get(file);
    }

    String symbol(String file, int cursor) {
        return qualified(elementAt(file, cursor));
    }

    /** Renaming a constructor renames its type. */
    String renamedSymbol(String file, int cursor) {
        Element element = elementAt(file, cursor);
        return qualified(element.getKind() == ElementKind.CONSTRUCTOR ? element.getEnclosingElement() : element);
    }

    /** The method, or constructor, that holds the position; the type where there is none. */
    String enclosingMember(String file, int position) {
        return qualified(enclosing(file, position, tree -> tree instanceof MethodTree || tree instanceof ClassTree));
    }

    String enclosingType(String file, int position) {
        return qualified(enclosing(file, position, ClassTree.class::isInstance));
    }

    String variable(String file, int cursor) {
        return qualified(InlineVariable.variableAt(compilation, unit(file), cursor));
    }

    String parameter(String file, int cursor) {
        return qualified(ReplaceParameterWithValue.parameterAt(compilation, unit(file), cursor));
    }

    String method(String file, int cursor) {
        return qualified(ReplaceDuplicateMethod.methodAt(compilation, file, cursor));
    }

    /** The variable that the statement at the cursor declares or assigns. */
    String assigned(String file, int cursor) {
        TreePath statement = RemoveDeadAssignment.statementAt(compilation, unit(file), cursor);
        if (statement.getLeaf() instanceof ExpressionStatementTree expression
                && expression.getExpression() instanceof AssignmentTree assignment) {
            TreePath assignmentPath = new TreePath(statement, assignment);
            statement = new TreePath(assignmentPath, assignment.getVariable());
        }
        return qualified(compilation.trees.getElement(statement));
    }

    /** The import at the cursor, as it is written. */
    String imported(String file, int cursor) {
        CompilationUnitTree unit = unit(file);
        return unit.getImports().stream()
                .filter(declaration -> contains(unit, declaration, cursor))
                .map(ImportTree::getQualifiedIdentifier)
                .map(Object::toString)
                .findFirst()
                .orElseThrow();
    }

    String parameterType(String file, int cursor, String parameterName) {
        ExecutableElement method = (ExecutableElement) elementAt(file, cursor);
        return method.getParameters().stream()
                .filter(parameter -> parameter.getSimpleName().contentEquals(parameterName))
                .map(parameter -> qualified(compilation.types.asElement(parameter.asType())))
                .findFirst()
                .orElseThrow();
    }

    String move(String file, int cursor, String targetName) {
        Element member = elementAt(file, cursor);
        TypeElement source = (TypeElement) member.getEnclosingElement();
        TypeElement target = compilation.elements.getTypeElement(targetName);
        String from = qualified(source);
        String to = qualified(target);
        // Only the packages tell two types of the same name apart.
        if (from.equals(to)) {
            from = source.getQualifiedName().toString();
            to = target.getQualifiedName().toString();
        }
        String name = member.getSimpleName().toString();
        return "Move `" + from + "." + name + "` -> `" + to + "." + name + "`";
    }

    /** The member or type directly below the comment at the position, or else the innermost around it, or else the file. */
    String commented(String file, int position) {
        CompilationUnitTree unit = unit(file);
        int below = ChangeComment.placeOfDeclarationBelow(text(file), position);
        TreePath[] found = new TreePath[2];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null && isNamedDeclaration(tree, getCurrentPath().getLeaf())) {
                    TreePath path = new TreePath(getCurrentPath(), tree);
                    if (found[0] == null && compilation.start(unit, tree) == below) {
                        found[0] = path;
                    }
                    if (contains(unit, tree, position)) {
                        found[1] = path;
                    }
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        TreePath declaration = found[0] == null ? found[1] : found[0];
        return declaration == null ? file : qualified(compilation.trees.getElement(declaration));
    }

    private static boolean isNamedDeclaration(Tree tree, Tree parent) {
        return tree instanceof MethodTree
                || tree instanceof ClassTree type && !type.getSimpleName().isEmpty()
                || tree instanceof VariableTree && parent instanceof ClassTree;
    }

    private CompilationUnitTree unit(String file) {
        return compilation.unitsByFile.get(file);
    }

    private Element elementAt(String file, int cursor) {
        return Occurrences.find(compilation).stream()
                .filter(occurrence -> occurrence.file().equals(file))
                .filter(occurrence -> occurrence.token().start() <= cursor
                        && cursor <= occurrence.token().end())
                .map(Occurrences.Occurrence::element)
                .findFirst()
                .orElseThrow();
    }

    /** The element of the innermost tree of the wanted sort that holds the position. */
    private Element enclosing(String file, int position, Predicate<Tree> wanted) {
        CompilationUnitTree unit = unit(file);
        TreePath[] innermost = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null && wanted.test(tree) && contains(unit, tree, position)) {
                    innermost[0] = new TreePath(getCurrentPath(), tree);
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        return compilation.trees.getElement(innermost[0]);
    }

    private boolean contains(CompilationUnitTree unit, Tree tree, int position) {
        return compilation.start(unit, tree) <= position && position <= compilation.end(unit, tree);
    }

    private static String qualified(Element element) {
        Deque<String> names = new ArrayDeque<>();
        for (Element e = element; e != null && !(e instanceof PackageElement); e = e.getEnclosingElement()) {
            Element named = e.getKind() == ElementKind.CONSTRUCTOR ? e.getEnclosingElement() : e;
            // Anonymous classes and initializer blocks have no name.
            if (!named.getSimpleName().isEmpty()) {
                names.addFirst(named.getSimpleName().toString());
            }
        }
        return String.join(".", names);
    }
}
