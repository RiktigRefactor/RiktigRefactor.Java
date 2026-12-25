package io.github.riktigrefactor.java.replaceparameter;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Calls;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.DynamicAccess;
import io.github.riktigrefactor.java.analysis.Expressions;
import io.github.riktigrefactor.java.analysis.Hierarchy;
import io.github.riktigrefactor.java.analysis.ListEdits;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.OutsideVisibility;
import io.github.riktigrefactor.java.analysis.Overriding;
import io.github.riktigrefactor.java.analysis.ParameterAnnotations;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.Roles;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.VariableElement;

/**
 * When every call of a method passes the same literal for a parameter, drops the parameter and the arguments and
 * assigns the literal to a local of the same name at the start of the body. The cursor is on the parameter.
 */
public final class ReplaceParameterWithValue {
    private ReplaceParameterWithValue() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive version: takes the first call's literal without comparing the others. */
    public static Outcome runNaive(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, true);
    }

    private static Outcome run(Map<String, String> sources, String file, int cursor, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        VariableElement parameter = parameterAt(compilation, unit, cursor);
        if (parameter == null
                || parameter.getKind() != ElementKind.PARAMETER
                || !(parameter.getEnclosingElement() instanceof ExecutableElement method)
                || method.getKind() != ElementKind.METHOD
                || !method.getParameters().contains(parameter)) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL, "The cursor is not on a parameter of a method.", file, cursor, cursor);
        }
        TreePath methodPath = compilation.trees.getPath(method);
        if (methodPath == null
                || !(methodPath.getLeaf() instanceof MethodTree methodTree)
                || methodTree.getBody() == null) {
            return Outcome.refuse(
                    RefusalCodes.NOT_RENAMEABLE,
                    "The method is not declared with a body in the workspace.",
                    file,
                    cursor,
                    cursor);
        }
        String methodFile = compilation.fileOfUnit.get(methodPath.getCompilationUnit());
        CompilationUnitTree methodUnit = methodPath.getCompilationUnit();
        String methodText = sources.get(methodFile);
        int index = method.getParameters().indexOf(parameter);
        VariableTree parameterTree = methodTree.getParameters().get(index);
        int methodStart = (int) compilation.start(methodUnit, methodTree);
        ParameterAnnotations annotations = new ParameterAnnotations(compilation, methodPath, parameterTree);
        if (!naive) {
            Outcome signatureRefusal = Roles.refusalToChange(compilation, method, methodFile, methodStart);
            if (signatureRefusal != null) {
                return signatureRefusal;
            }
            Outcome dynamicAccess = DynamicAccess.refusal(
                    compilation, Set.of(method.getSimpleName().toString()));
            if (dynamicAccess != null) {
                return dynamicAccess;
            }
            if (method.isVarArgs()) {
                return refuse(
                        RefusalCodes.INVALID_SELECTION, "The method has a varargs parameter.", methodFile, methodStart);
            }
            Outcome annotationRefusal = annotations.refusal();
            if (annotationRefusal != null) {
                return annotationRefusal;
            }
            if (parameterTree.getModifiers().getFlags().contains(Modifier.FINAL)
                    && Expressions.canBeConstant(parameter.asType())) {
                return refuse(
                        RefusalCodes.CONSTANT_EXPRESSION,
                        "The parameter is final, so a local with a literal value would be a compile-time constant, which can change conversions and the identity of strings.",
                        methodFile,
                        methodStart);
            }
            Hierarchy.Result hierarchy = new Hierarchy(compilation).of(method);
            if (hierarchy.methods().size() != 1 || hierarchy.externalOverridden() != null) {
                return refuse(
                        RefusalCodes.DYNAMIC_DISPATCH,
                        "The method overrides, or is overridden by, another method, so not every call can be found.",
                        methodFile,
                        methodStart);
            }
        }
        Calls.Result calls = Calls.of(compilation, method);
        if (!naive && calls.other() != null) {
            return refuse(
                    RefusalCodes.UNFOLLOWABLE_REFERENCE,
                    "The method is used other than by calling it, such as through a method reference.",
                    calls.other().file(),
                    (int) calls.other().start());
        }
        if (calls.calls().isEmpty()) {
            return refuse(
                    RefusalCodes.NO_CALLS, "The method has no calls to take the value from.", methodFile, methodStart);
        }
        String value = null;
        com.sun.source.tree.Tree.Kind valueKind = null;
        javax.lang.model.type.TypeMirror valueType = null;
        List<TextEdit> edits = new ArrayList<>();
        for (Calls.Site site : calls.calls()) {
            MethodInvocationTree call = (MethodInvocationTree) site.invocation().getLeaf();
            CompilationUnitTree callUnit = site.invocation().getCompilationUnit();
            String callText = sources.get(site.file());
            if (call.getArguments().size() != method.getParameters().size()) {
                return refuse(
                        RefusalCodes.UNFOLLOWABLE_REFERENCE, "A call does not pass every parameter.", site.file(), (int)
                                compilation.start(callUnit, call));
            }
            ExpressionTree argument = call.getArguments().get(index);
            TreePath argumentPath = new TreePath(site.invocation(), argument);
            boolean literal = argument instanceof LiteralTree
                    || (argument instanceof UnaryTree unary
                            && (unary.getKind() == Tree.Kind.UNARY_MINUS || unary.getKind() == Tree.Kind.UNARY_PLUS)
                            && unary.getExpression() instanceof LiteralTree);
            if (!literal) {
                return refuse(
                        RefusalCodes.NOT_A_LITERAL, "A call passes something other than a literal.", site.file(), (int)
                                compilation.start(callUnit, argument));
            }
            String argumentText = callText.substring(
                            (int) compilation.start(callUnit, argument), (int) compilation.end(callUnit, argument))
                    .replaceAll("\\s+", "");
            var argumentType = compilation.trees.getTypeMirror(argumentPath);
            if (value == null) {
                value = argumentText;
                valueType = argumentType;
            } else if (!naive
                    && (!value.equals(argumentText) || !compilation.types.isSameType(valueType, argumentType))) {
                return refuse(
                        RefusalCodes.DIFFERENT_VALUES, "The calls do not all pass the same literal.", site.file(), (int)
                                compilation.start(callUnit, argument));
            }
            List<ListEdits.Item> items = new ArrayList<>();
            for (ExpressionTree each : call.getArguments()) {
                items.add(new ListEdits.Item(
                        (int) compilation.start(callUnit, each), (int) compilation.end(callUnit, each)));
            }
            TextEdit removal = ListEdits.remove(site.file(), items, index);
            edits.add(removal);
        }
        List<ListEdits.Item> items = new ArrayList<>();
        for (VariableTree each : methodTree.getParameters()) {
            items.add(new ListEdits.Item(
                    (int) compilation.start(methodUnit, each), (int) compilation.end(methodUnit, each)));
        }
        TextEdit parameterRemoval = ListEdits.remove(methodFile, items, index);
        edits.add(parameterRemoval);
        BlockTree body = methodTree.getBody();
        String indentation;
        if (body.getStatements().isEmpty()) {
            String methodIndentation = Names.indentationBefore(methodText, methodStart);
            indentation = (methodIndentation == null ? "" : methodIndentation) + "    ";
        } else {
            indentation = Names.indentationBefore(methodText, (int)
                    compilation.start(methodUnit, body.getStatements().getFirst()));
            if (indentation == null) {
                return refuse(
                        RefusalCodes.NO_STATEMENT_CONTEXT,
                        "The first statement shares its line with the opening brace.",
                        methodFile,
                        methodStart);
            }
        }
        String literalText = callLiteralText(calls.calls().getFirst(), compilation, sources, index);
        edits.add(TextEdit.insert(
                methodFile,
                (int) compilation.start(methodUnit, body) + 1,
                "\n" + indentation + annotations.declarationOfALocal() + " = " + literalText + ";"));
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Bindings originalBindings = Bindings.of(compilation, Map.of());
        String parameterKey = originalBindings.elementKey(parameter);
        String methodKey = originalBindings.elementKey(method);
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> String.valueOf(error.getCode()).startsWith("compiler.err.already.defined")
                        ? RefusalCodes.CONFLICTING_DECLARATION
                        : RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                old -> Verification.elementIs(old.binding(), methodKey)
                        ? methodKey + Verification.ANY_TYPE
                        : Verification.replaceElement(
                                old.binding(), parameterKey, "inserted LOCAL_VARIABLE " + parameter.getSimpleName()));
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        String changedOverriding = Overriding.change(compilation, verification);
        if (changedOverriding != null) {
            return refuse(
                    RefusalCodes.OVERRIDING_WOULD_CHANGE,
                    "Without the parameter, the method would change which methods override which: " + changedOverriding,
                    methodFile,
                    methodStart);
        }
        List<Warning> warnings = annotations.warnings();
        warnings.addAll(OutsideVisibility.warnings(
                compilation,
                List.of(method),
                "which no longer takes the parameter '" + parameter.getSimpleName() + "'."));
        return Results.success(compilation, edits, warnings);
    }

    private static String callLiteralText(
            Calls.Site site, Compilation compilation, Map<String, String> sources, int index) {
        MethodInvocationTree call = (MethodInvocationTree) site.invocation().getLeaf();
        var unit = site.invocation().getCompilationUnit();
        ExpressionTree argument = call.getArguments().get(index);
        return sources.get(site.file())
                .substring((int) compilation.start(unit, argument), (int) compilation.end(unit, argument));
    }

    public static VariableElement parameterAt(Compilation compilation, CompilationUnitTree unit, int cursor) {
        VariableElement[] found = new VariableElement[1];
        String text = compilation.sources.get(compilation.fileOfUnit.get(unit));
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitVariable(VariableTree node, Void unused) {
                if (compilation.trees.getElement(getCurrentPath()) instanceof VariableElement v
                        && v.getKind() == ElementKind.PARAMETER) {
                    String name = node.getName().toString();
                    int end = (int) compilation.end(unit, node);
                    if (end >= name.length()
                            && text.startsWith(name, end - name.length())
                            && end - name.length() <= cursor
                            && cursor <= end) {
                        found[0] = v;
                    }
                }
                return super.visitVariable(node, unused);
            }

            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                if (compilation.start(unit, node) <= cursor
                        && cursor <= compilation.end(unit, node)
                        && compilation.trees.getElement(getCurrentPath()) instanceof VariableElement v
                        && v.getKind() == ElementKind.PARAMETER) {
                    found[0] = v;
                }
                return null;
            }
        }.scan(new TreePath(unit), null);
        return found[0];
    }

    private static Outcome refuse(String code, String message, String file, int at) {
        return Outcome.refuse(code, message, file, at, at);
    }
}
