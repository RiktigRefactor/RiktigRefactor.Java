package io.github.riktigrefactor.java.extractvariable;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Place;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.ClassFiles;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.EditMap;
import io.github.riktigrefactor.java.analysis.EvaluationOrder;
import io.github.riktigrefactor.java.analysis.Expressions;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.TypeNames;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;

/**
 * Assigns a selected expression to a new local variable declared just before its statement, and uses the variable in
 * its place, when evaluating the expression earlier cannot be observed.
 */
public final class ExtractVariable {
    private ExtractVariable() {}

    public static Outcome run(
            Map<String, String> sources, String file, int start, int end, String name, List<Place> additional) {
        return run(sources, file, start, end, name, additional, false);
    }

    /** The deliberately naive Extract Variable: no precondition checks and no verification. */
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
        TreePath expression = Expressions.find(compilation, file, start, end);
        if (expression == null) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION, "The selection is not exactly one expression.", file, start, end);
        }
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = compilation.sources.get(file);
        int selectionStart = (int) compilation.start(unit, expression.getLeaf());
        int selectionEnd = (int) compilation.end(unit, expression.getLeaf());
        TreePath statement;
        String typeText;
        boolean bareName = false;
        if (naive) {
            statement = statementOf(expression);
            typeText = compilation.trees.getTypeMirror(expression).toString();
        } else {
            Outcome refusal = checkExpression(compilation, expression, file, selectionStart, selectionEnd);
            if (refusal != null) {
                return refusal;
            }
            if (!SourceVersion.isIdentifier(name)
                    || SourceVersion.isKeyword(name)
                    || "var".equals(name)
                    || "yield".equals(name)
                    || "record".equals(name)) {
                return refuse(
                        RefusalCodes.INVALID_IDENTIFIER,
                        "'" + name + "' is not a valid variable name.",
                        file,
                        selectionStart,
                        selectionEnd);
            }
            EvaluationOrder.Result order = EvaluationOrder.check(compilation, expression);
            if (order.problem() != null) {
                return refuse(order.code(), order.problem(), file, selectionStart, selectionEnd);
            }
            statement = order.statement();
            bareName = expression.getLeaf() instanceof IdentifierTree;
            TreePath method = Names.enclosingMethod(statement);
            if (method == null) {
                return refuse(
                        RefusalCodes.NO_STATEMENT_CONTEXT,
                        "The statement is not inside a method.",
                        file,
                        selectionStart,
                        selectionEnd);
            }
            if (Names.written(
                    compilation,
                    file,
                    compilation.start(unit, method.getLeaf()),
                    compilation.end(unit, method.getLeaf()),
                    name)) {
                return refuse(
                        RefusalCodes.CONFLICTING_DECLARATION,
                        "The name '" + name + "' is already used in the method.",
                        file,
                        selectionStart,
                        selectionEnd);
            }
            typeText = Expressions.writableType(compilation.trees.getTypeMirror(expression));
            if (typeText == null) {
                return refuse(
                        RefusalCodes.TYPE_NOT_NAMEABLE,
                        "The type of the expression can't be written.",
                        file,
                        selectionStart,
                        selectionEnd);
            }
            typeText = typeNames.of(compilation.trees.getTypeMirror(expression), file, statement);
        }
        int statementStart = (int) compilation.start(unit, statement.getLeaf());
        String indentation = Names.indentationBefore(text, statementStart);
        if (indentation == null) {
            if (naive) {
                indentation = "";
            } else {
                return refuse(
                        RefusalCodes.NO_STATEMENT_CONTEXT,
                        "The statement shares its line with other code.",
                        file,
                        selectionStart,
                        selectionEnd);
            }
        }
        final boolean bareNameFinal = bareName;
        final int selectionStartFinal = selectionStart;
        final int selectionEndFinal = selectionEnd;
        TextEdit declaration = TextEdit.copy(
                compilation.sources,
                file,
                statementStart,
                statementStart,
                file,
                selectionStart,
                selectionEnd,
                typeText + " " + name + " = ",
                ";\n" + indentation,
                List.of());
        List<TextEdit> edits =
                new ArrayList<>(List.of(declaration, new TextEdit(file, selectionStart, selectionEnd, name)));
        Set<Integer> starts = new HashSet<>(Set.of(selectionStart));
        for (Place place : additional) {
            if (!starts.add(place.start())) {
                return refuse(
                        RefusalCodes.INVALID_SELECTION,
                        "The same occurrence is given twice.",
                        place.file(),
                        place.start(),
                        place.end());
            }
            if (!naive) {
                Outcome refusal = checkOccurrence(compilation, expression, statement, file, place);
                if (refusal != null) {
                    return refusal;
                }
            }
            edits.add(new TextEdit(place.file(), place.start(), place.end(), name));
        }
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        edits.addAll(typeNames.imports());
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                old -> {
                    if (bareNameFinal
                            && old.file().equals(file)
                            && old.start() == selectionStartFinal
                            && old.end() == selectionEndFinal
                            && old.binding().contains(" : ")) {
                        // A bare name selection is both copied into the declaration and replaced by the variable.
                        String typePart = old.binding().substring(old.binding().indexOf(" : "));
                        return old.binding() + " ; inserted LOCAL_VARIABLE " + name + typePart;
                    }
                    return old.binding();
                });
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        if (!hasTheType(
                verification, file, name, selectionStart, compilation.trees.getTypeMirror(expression), compilation)) {
            return refuse(
                    RefusalCodes.BINDING_WOULD_CHANGE,
                    "The variable would not have the type of the expression, "
                            + compilation.trees.getTypeMirror(expression) + ".",
                    file,
                    selectionStart,
                    selectionEnd);
        }
        if (mayBeOfAnotherType(compilation, expression)
                && !ClassFiles.of(compilation)
                        .casts()
                        .equals(ClassFiles.of(verification.edited).casts())) {
            return refuse(
                    RefusalCodes.TARGET_TYPED_EXPRESSION,
                    "The expression reads a generic member, and the variable would add a cast that the code does not"
                            + " make now, which throws when the value is not of that type (heap pollution).",
                    file,
                    selectionStart,
                    selectionEnd);
        }
        return Results.success(compilation, edits);
    }

    /** The new variable is the one whose initializer is the copy of the selection. */
    private static boolean hasTheType(
            Verification verification,
            String file,
            String name,
            int selectionStart,
            TypeMirror type,
            Compilation original) {
        Compilation edited = verification.edited;
        CompilationUnitTree unit = edited.unitsByFile.get(file);
        EditMap map = EditMap.of(file, verification.editsByFile);
        boolean[] isRight = new boolean[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitVariable(VariableTree variable, Void unused) {
                if (variable.getName().contentEquals(name) && variable.getInitializer() != null) {
                    EditMap.Span origin = map.map(
                            edited.start(unit, variable.getInitializer()), edited.end(unit, variable.getInitializer()));
                    if (origin != null
                            && origin.viaCopy()
                            && origin.start() == selectionStart
                            && edited.trees.getElement(getCurrentPath()) instanceof VariableElement declared) {
                        isRight[0] = TypeNames.isDeclaredAs(type, original, declared, edited);
                    }
                }
                return super.visitVariable(variable, unused);
            }
        }.scan(new TreePath(unit), null);
        return isRight[0];
    }

    /**
     * Why the variable can't stand at an additional occurrence, or null. It can where it holds what evaluating the
     * expression there would give.
     */
    private static Outcome checkOccurrence(
            Compilation compilation, TreePath selection, TreePath statement, String file, Place place) {
        TreePath other =
                place.file().equals(file) ? Expressions.find(compilation, file, place.start(), place.end()) : null;
        if (other == null || !written(compilation, other).equals(written(compilation, selection))) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "An additional occurrence is not an expression written the same as the selection, in its file.",
                    place.file(),
                    place.start(),
                    place.end());
        }
        Outcome notAValue = checkExpression(compilation, other, file, place.start(), place.end());
        if (notAValue != null) {
            return notAValue;
        }
        List<? extends StatementTree> fromTheStatementOn = fromTheStatementOn(statement);
        if (!isIn(other, fromTheStatementOn)) {
            return refuse(
                    RefusalCodes.EVALUATION_ORDER,
                    "An additional occurrence is not in the selection's statement or a later one of its block, outside"
                            + " lambdas and classes.",
                    file,
                    place.start(),
                    place.end());
        }
        Set<Element> assigned = new HashSet<>();
        for (StatementTree later : fromTheStatementOn) {
            assigned.addAll(new Support(compilation).assignedLocals(new TreePath(statement.getParentPath(), later)));
        }
        List<Element> read = new ArrayList<>();
        List<Element> readThere = new ArrayList<>();
        boolean sameValue = (selection.getLeaf() instanceof IdentifierTree || isPrimitive(compilation, selection))
                && givesTheSameAgain(compilation, selection, assigned, read)
                && givesTheSameAgain(compilation, other, assigned, readThere)
                && read.equals(readThere);
        if (!sameValue) {
            return refuse(
                    RefusalCodes.EVALUATION_ORDER,
                    "Evaluating the expression at an additional occurrence may not give the value that the variable"
                            + " holds.",
                    file,
                    place.start(),
                    place.end());
        }
        return null;
    }

    private static String written(Compilation compilation, TreePath path) {
        CompilationUnitTree unit = path.getCompilationUnit();
        return compilation
                .sources
                .get(compilation.fileOfUnit.get(unit))
                .substring((int) compilation.start(unit, path.getLeaf()), (int) compilation.end(unit, path.getLeaf()));
    }

    private static List<? extends StatementTree> fromTheStatementOn(TreePath statement) {
        Tree container = statement.getParentPath().getLeaf();
        List<? extends StatementTree> siblings =
                container instanceof BlockTree block ? block.getStatements() : ((CaseTree) container).getStatements();
        return siblings.subList(siblings.indexOf(statement.getLeaf()), siblings.size());
    }

    private static boolean isIn(TreePath path, List<? extends StatementTree> statements) {
        for (TreePath p = path; p != null; p = p.getParentPath()) {
            if (statements.contains(p.getLeaf())) {
                return true;
            }
            if (p.getLeaf() instanceof LambdaExpressionTree || p.getLeaf() instanceof ClassTree) {
                return false;
            }
        }
        return false;
    }

    private static boolean isPrimitive(Compilation compilation, TreePath path) {
        var type = compilation.trees.getTypeMirror(path);
        return type != null && type.getKind().isPrimitive();
    }

    /**
     * Whether the expression is made only of locals that are not assigned, literals, constants and operators on
     * primitive values, so that it has no effect and gives the same value each time. Adds what it reads to
     * {@code read}.
     */
    private static boolean givesTheSameAgain(
            Compilation compilation, TreePath path, Set<Element> assigned, List<Element> read) {
        return switch (path.getLeaf()) {
            case IdentifierTree name -> {
                Element element = compilation.trees.getElement(path);
                read.add(element);
                boolean unchangingLocal = (element.getKind() == ElementKind.LOCAL_VARIABLE
                                || element.getKind() == ElementKind.PARAMETER
                                || element.getKind() == ElementKind.BINDING_VARIABLE
                                || element.getKind() == ElementKind.EXCEPTION_PARAMETER)
                        && !assigned.contains(element);
                yield unchangingLocal
                        || (element instanceof VariableElement variable && variable.getConstantValue() != null);
            }
            case LiteralTree literal -> true;
            case ParenthesizedTree t ->
                givesTheSameAgain(compilation, new TreePath(path, t.getExpression()), assigned, read);
            case TypeCastTree t ->
                isPrimitive(compilation, path)
                        && isPrimitiveOperand(compilation, new TreePath(path, t.getExpression()), assigned, read);
            case UnaryTree t ->
                switch (t.getKind()) {
                    case UNARY_PLUS, UNARY_MINUS, BITWISE_COMPLEMENT, LOGICAL_COMPLEMENT ->
                        isPrimitiveOperand(compilation, new TreePath(path, t.getExpression()), assigned, read);
                    default -> false;
                };
            case BinaryTree t ->
                isPrimitiveOperand(compilation, new TreePath(path, t.getLeftOperand()), assigned, read)
                        && isPrimitiveOperand(compilation, new TreePath(path, t.getRightOperand()), assigned, read);
            default -> false;
        };
    }

    private static boolean isPrimitiveOperand(
            Compilation compilation, TreePath path, Set<Element> assigned, List<Element> read) {
        return isPrimitive(compilation, path) && givesTheSameAgain(compilation, path, assigned, read);
    }

    /** Whether the value may come from a generic member, so that nothing has checked its type yet. */
    private static boolean mayBeOfAnotherType(Compilation compilation, TreePath expression) {
        if (isPrimitive(compilation, expression)) {
            return false;
        }
        return switch (expression.getLeaf()) {
            case IdentifierTree name -> Expressions.wouldBeCastToItsType(compilation, expression);
            case MemberSelectTree select -> Expressions.wouldBeCastToItsType(compilation, expression);
            case MethodInvocationTree call -> Expressions.wouldBeCastToItsType(compilation, expression);
            case BinaryTree operation -> false;
            case NewClassTree creation -> false;
            case NewArrayTree creation -> false;
            case TypeCastTree cast -> false;
            default -> true;
        };
    }

    private static TreePath statementOf(TreePath path) {
        TreePath p = path;
        while (!(p.getLeaf() instanceof StatementTree)) {
            p = p.getParentPath();
        }
        return p;
    }

    private static Outcome checkExpression(Compilation compilation, TreePath path, String file, int start, int end) {
        Tree tree = path.getLeaf();
        Tree parent = path.getParentPath().getLeaf();
        Element element = compilation.trees.getElement(path);
        if (element instanceof TypeElement
                || element instanceof PackageElement
                || (parent instanceof MethodInvocationTree call && call.getMethodSelect() == tree)
                || (tree instanceof IdentifierTree id && (id.getName().contentEquals("super")))) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The selection does not denote a value.", file, start, end);
        }
        if (tree instanceof LambdaExpressionTree
                || tree instanceof MemberReferenceTree
                || tree instanceof SwitchExpressionTree
                || (tree instanceof NewArrayTree array && array.getType() == null)
                || (tree instanceof LiteralTree literal && literal.getKind() == Tree.Kind.NULL_LITERAL)) {
            return refuse(
                    RefusalCodes.TARGET_TYPED_EXPRESSION,
                    "The expression's type depends on where it is used.",
                    file,
                    start,
                    end);
        }
        if (Expressions.isConstant(compilation, path)) {
            return refuse(
                    RefusalCodes.CONSTANT_EXPRESSION,
                    "The expression is a constant expression, which a variable would no longer be.",
                    file,
                    start,
                    end);
        }
        if (parent instanceof AssignmentTree assignment && assignment.getVariable() == tree) {
            return refuse(RefusalCodes.SELECTION_IS_VARIABLE, "The expression is assigned to.", file, start, end);
        }
        var type = compilation.trees.getTypeMirror(path);
        if (type == null || type.getKind() == TypeKind.VOID) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The expression has no value.", file, start, end);
        }
        return null;
    }

    private static Outcome refuse(String code, String message, String file, int start, int end) {
        return Outcome.refuse(code, message, file, start, end);
    }
}
