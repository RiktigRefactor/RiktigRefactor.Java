package io.github.riktigrefactor.java.extractvariable;

import io.github.riktigrefactor.java.analysis.Results;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.EvaluationOrder;
import io.github.riktigrefactor.java.analysis.Expressions;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.List;
import java.util.Map;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;

/**
 * Assigns a selected expression to a new local variable declared just before its statement, and uses the variable in
 * its place, when evaluating the expression earlier cannot be observed.
 */
public final class ExtractVariable {
    private ExtractVariable() {}

    public static Outcome run(Map<String, String> sources, String file, int start, int end, String name) {
        return run(sources, file, start, end, name, false);
    }

    /** The deliberately naive Extract Variable: no precondition checks and no verification. */
    public static Outcome runNaive(Map<String, String> sources, String file, int start, int end, String name) {
        return run(sources, file, start, end, name, true);
    }

    private static Outcome run(
            Map<String, String> sources, String file, int start, int end, String name, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        TreePath expression = Expressions.find(compilation, file, start, end);
        if (expression == null) {
            return refuse(
                    RefusalCodes.INVALID_SELECTION, "The selection is not exactly one expression.", file, start, end);
        }
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = sources.get(file);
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
                String code = order.problem().contains("block")
                                || order.problem().contains("first statement")
                                || order.problem().contains("declarator")
                        ? RefusalCodes.NO_STATEMENT_CONTEXT
                        : RefusalCodes.EVALUATION_ORDER;
                return refuse(code, order.problem(), file, selectionStart, selectionEnd);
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
                sources,
                file,
                statementStart,
                statementStart,
                file,
                selectionStart,
                selectionEnd,
                typeText + " " + name + " = ",
                ";\n" + indentation,
                List.of());
        List<TextEdit> edits = List.of(declaration, new TextEdit(file, selectionStart, selectionEnd, name));
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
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
        return Results.success(compilation, edits);
    }

    private static TreePath statementOf(TreePath path) {
        TreePath p = path;
        while (!(p.getLeaf() instanceof com.sun.source.tree.StatementTree)) {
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
