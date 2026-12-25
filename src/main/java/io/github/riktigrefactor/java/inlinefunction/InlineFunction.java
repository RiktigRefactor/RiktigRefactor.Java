package io.github.riktigrefactor.java.inlinefunction;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.ClassDependentCode;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.CopiedCode;
import io.github.riktigrefactor.java.analysis.EvaluationOrder;
import io.github.riktigrefactor.java.analysis.Expressions;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.SourceTypes;
import io.github.riktigrefactor.java.analysis.StaticInitialization;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.TypeNames;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;

/**
 * Replaces the call at the cursor of a static method with the method's body: the arguments are assigned to new locals
 * named after the parameters, the statements before the {@code return} run before the call's statement, and the
 * returned expression takes the call's place. The definition stays.
 */
public final class InlineFunction {
    private InlineFunction() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive Inline Function: no checks of names, evaluation order or types. */
    public static Outcome runNaive(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, true);
    }

    private static Outcome run(Map<String, String> sources, String file, int cursor, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        if (naive) {
            return inline(compilation, file, cursor, true, TypeNames.qualified(compilation));
        }
        return TypeNames.shortestThat(
                compilation,
                Outcome.Success.class::isInstance,
                names -> inline(compilation, file, cursor, false, names));
    }

    private static Outcome inline(
            Compilation compilation, String file, int cursor, boolean naive, TypeNames typeNames) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = compilation.sources.get(file);
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
                long start = compilation.start(unit, node.getMethodSelect());
                long end = compilation.end(unit, node.getMethodSelect());
                if (node.getMethodSelect() instanceof MemberSelectTree select) {
                    start = end - select.getIdentifier().length();
                }
                if (start <= cursor && cursor <= end) {
                    found[0] = getCurrentPath();
                }
                return super.visitMethodInvocation(node, unused);
            }
        }.scan(new TreePath(unit), null);
        if (found[0] == null) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL, "The cursor is not on the name of a call.", file, cursor, cursor);
        }
        TreePath callPath = found[0];
        MethodInvocationTree call = (MethodInvocationTree) callPath.getLeaf();
        int callStart = (int) compilation.start(unit, call);
        int callEnd = (int) compilation.end(unit, call);
        if (!(compilation.trees.getElement(callPath) instanceof ExecutableElement method)
                || method.getKind() != ElementKind.METHOD
                || compilation.trees.getPath(method) == null
                || !(compilation.trees.getPath(method).getLeaf() instanceof MethodTree methodTree)
                || methodTree.getBody() == null) {
            return refuse(
                    RefusalCodes.NOT_RENAMEABLE,
                    "The called method is not declared with a body in the workspace.",
                    file,
                    callStart);
        }
        TreePath methodPath = compilation.trees.getPath(method);
        CompilationUnitTree methodUnit = methodPath.getCompilationUnit();
        String methodFile = compilation.fileOfUnit.get(methodUnit);
        String methodText = compilation.sources.get(methodFile);
        List<? extends StatementTree> statements = methodTree.getBody().getStatements();
        boolean isVoid = method.getReturnType().getKind() == TypeKind.VOID;
        if (!method.getModifiers().contains(Modifier.STATIC)
                || !method.getTypeParameters().isEmpty()
                || method.isVarArgs()) {
            return refuse(
                    RefusalCodes.NOT_STATIC,
                    "Only a static, non-generic method without varargs can be inlined.",
                    file,
                    callStart);
        }
        if (!naive && method.getModifiers().contains(Modifier.SYNCHRONIZED)) {
            return refuse(
                    RefusalCodes.SYNCHRONIZED_OR_NATIVE,
                    "The method is synchronized, and the inlined body would not hold the lock.",
                    file,
                    callStart);
        }
        if (!naive) {
            Outcome refusal = checkCallInitializesNothing(compilation, method, callPath, file, callStart);
            if (refusal != null) {
                return refusal;
            }
            boolean staysInItsClass = method.getEnclosingElement().equals(enclosingClass(compilation, callPath));
            String classDependent = staysInItsClass ? null : ClassDependentCode.problem(compilation, methodPath);
            if (classDependent != null) {
                return refuse(RefusalCodes.CLASS_DEPENDENT_CODE, classDependent, file, callStart);
            }
        }
        if (statements.isEmpty() && isVoid) {
            return refuse(RefusalCodes.NOT_SIMPLE_BODY, "The body is empty.", file, callStart);
        }
        ReturnTree finalReturn = null;
        List<? extends StatementTree> leading = statements;
        if (!isVoid) {
            if (statements.isEmpty()
                    || !(statements.getLast() instanceof ReturnTree last)
                    || last.getExpression() == null) {
                return refuse(
                        RefusalCodes.NOT_SIMPLE_BODY, "The body must end with a return of a value.", file, callStart);
            }
            finalReturn = last;
            leading = statements.subList(0, statements.size() - 1);
        }
        TreePath callerMethod = Names.enclosingMethod(callPath);
        if (callerMethod == null) {
            return refuse(RefusalCodes.NO_STATEMENT_CONTEXT, "The call is not inside a method.", file, callStart);
        }
        TreePath statement;
        if (isVoid) {
            if (!(callPath.getParentPath().getLeaf() instanceof ExpressionStatementTree)
                    || !(callPath.getParentPath().getParentPath().getLeaf() instanceof BlockTree)) {
                return refuse(
                        RefusalCodes.NO_STATEMENT_CONTEXT,
                        "A call of a void method must be a statement of its own.",
                        file,
                        callStart);
            }
            statement = callPath.getParentPath();
        } else {
            EvaluationOrder.Result order = EvaluationOrder.check(compilation, callPath);
            if (order.problem() != null && !naive) {
                return refuse(order.code(), order.problem(), file, callStart);
            }
            statement = order.statement();
            if (statement == null && naive) {
                statement = callPath;
                while (!(statement.getLeaf() instanceof StatementTree)) {
                    statement = statement.getParentPath();
                }
            }
            if (statement == null) {
                return refuse(RefusalCodes.NO_STATEMENT_CONTEXT, order.problem(), file, callStart);
            }
        }
        boolean qualifierOk = !(call.getMethodSelect() instanceof MemberSelectTree select)
                || compilation.trees.getElement(new TreePath(new TreePath(callPath, select), select.getExpression()))
                                instanceof Element e
                        && (e instanceof TypeElement || e.getKind() == ElementKind.PACKAGE);
        if (!qualifierOk) {
            return refuse(
                    RefusalCodes.RECEIVER_HAS_EFFECTS,
                    "The call is qualified by an expression, not by a type.",
                    file,
                    callStart);
        }
        String problem =
                naive ? null : checkBody(compilation, methodPath, methodTree, finalReturn, methodText, methodUnit);
        if (problem != null) {
            return refuse(RefusalCodes.NOT_SIMPLE_BODY, problem, file, callStart);
        }
        if (call.getArguments().size() != method.getParameters().size()) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The call does not pass every parameter.", file, callStart);
        }
        int statementStart = (int) compilation.start(unit, statement.getLeaf());
        int statementEnd = (int) compilation.end(unit, statement.getLeaf());
        String indentation = Names.indentationBefore(text, statementStart);
        if (indentation == null) {
            return refuse(
                    RefusalCodes.NO_STATEMENT_CONTEXT,
                    "The statement shares its line with other code.",
                    file,
                    callStart);
        }
        Map<Element, Element> callersOwnVariables =
                naive ? Map.of() : callersOwnVariables(compilation, method, callPath);
        if (!naive) {
            List<String> newNames = new ArrayList<>();
            method.getParameters().stream()
                    .filter(parameter -> !callersOwnVariables.containsKey(parameter))
                    .forEach(p -> newNames.add(p.getSimpleName().toString()));
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitVariable(VariableTree node, Void unused) {
                    newNames.add(node.getName().toString());
                    return super.visitVariable(node, unused);
                }
            }.scan(new TreePath(methodPath, methodTree.getBody()), null);
            CompilationUnitTree callerUnit = callerMethod.getCompilationUnit();
            for (String name : newNames) {
                if (Names.written(
                        compilation,
                        file,
                        compilation.start(callerUnit, callerMethod.getLeaf()),
                        compilation.end(callerUnit, callerMethod.getLeaf()),
                        name)) {
                    return Outcome.refuse(
                            RefusalCodes.CONFLICTING_DECLARATION,
                            "The name '" + name + "' is already used in the calling method.",
                            file,
                            callStart,
                            callStart);
                }
            }
            String names = freeNameProblem(compilation, methodPath, methodTree, callerMethod, file, methodFile);
            if (names != null) {
                return refuse(RefusalCodes.BINDING_WOULD_CHANGE, names, file, callStart);
            }
        }
        StringBuilder before = new StringBuilder();
        for (int i = 0; i < method.getParameters().size(); i++) {
            VariableElement parameter = method.getParameters().get(i);
            if (callersOwnVariables.containsKey(parameter)) {
                continue;
            }
            String type = Expressions.writableType(parameter.asType());
            if (type == null || parameter.asType().getKind() == TypeKind.TYPEVAR) {
                return refuse(
                        RefusalCodes.TYPE_NOT_NAMEABLE,
                        "A parameter's type can't be written at the call.",
                        file,
                        callStart);
            }
            ExpressionTree argument = call.getArguments().get(i);
            before.append(typeNames.of(parameter.asType(), file, callPath))
                    .append(' ')
                    .append(parameter.getSimpleName())
                    .append(" = ")
                    .append(text, (int) compilation.start(unit, argument), (int) compilation.end(unit, argument))
                    .append(";\n")
                    .append(indentation);
        }
        int parametersLength = before.length();
        String methodIndentation = leading.isEmpty()
                ? ""
                : Names.indentationBefore(methodText, (int) compilation.start(methodUnit, leading.getFirst()));
        if (methodIndentation == null) {
            return refuse(
                    RefusalCodes.NOT_SIMPLE_BODY,
                    "The first statement of the body shares its line with the brace.",
                    file,
                    callStart);
        }
        if (!leading.isEmpty()) {
            String statementsText = methodText.substring((int) compilation.start(methodUnit, leading.getFirst()), (int)
                    compilation.end(methodUnit, leading.getLast()));
            before.append(reindent(statementsText, methodIndentation, indentation))
                    .append("\n")
                    .append(indentation);
        }
        List<TextEdit> edits = new ArrayList<>();
        int bodyStartInResult;
        int bodyLengthInResult;
        int returnedStartInResult = 0;
        int returnedLengthInResult = 0;
        if (isVoid) {
            String inner = before.toString().stripTrailing();
            String opening = "{\n" + indentation + "    ";
            String replacement =
                    opening + inner.replace("\n" + indentation, "\n" + indentation + "    ") + "\n" + indentation + "}";
            bodyStartInResult = statementStart
                    + opening.length()
                    + inner.substring(0, parametersLength)
                            .replace("\n" + indentation, "\n" + indentation + "    ")
                            .length();
            bodyLengthInResult = statementStart + replacement.length() - bodyStartInResult;
            edits.add(new TextEdit(file, statementStart, statementEnd, replacement));
        } else {
            ExpressionTree returned = finalReturn.getExpression();
            if (!naive) {
                var returnedType =
                        compilation.trees.getTypeMirror(new TreePath(new TreePath(methodPath, finalReturn), returned));
                if (!compilation.types.isSameType(returnedType, method.getReturnType())) {
                    return refuse(
                            RefusalCodes.TARGET_TYPED_EXPRESSION,
                            "The returned expression's type differs from the method's return type.",
                            file,
                            callStart);
                }
                TreePath result = new TreePath(new TreePath(methodPath, finalReturn), returned);
                if (Expressions.wouldBeCastToItsType(compilation, result)
                        && !isAssignedToItsType(compilation, callPath)) {
                    return refuse(
                            RefusalCodes.TARGET_TYPED_EXPRESSION,
                            "The method returns a value of a generic member, which the return casts to the method's"
                                    + " type; in the call's place, it might not be cast.",
                            file,
                            callStart);
                }
                if (returned instanceof com.sun.source.tree.LambdaExpressionTree
                        || returned instanceof com.sun.source.tree.MemberReferenceTree
                        || returned instanceof com.sun.source.tree.ConditionalExpressionTree
                        || returned instanceof com.sun.source.tree.SwitchExpressionTree) {
                    return refuse(
                            RefusalCodes.TARGET_TYPED_EXPRESSION,
                            "The returned expression's type depends on its context.",
                            file,
                            callStart);
                }
            }
            TreePath returnedPath = new TreePath(new TreePath(methodPath, finalReturn), returned);
            if (!naive
                    && Expressions.isConstant(compilation, returnedPath)
                    && Expressions.wouldFormAConstant(compilation, callPath, null)) {
                return refuse(
                        RefusalCodes.CONSTANT_EXPRESSION,
                        "With the returned value in the call's place, an expression here would be a compile-time constant, which can change conversions and the identity of strings.",
                        file,
                        callStart);
            }
            String returnedText = reindent(
                    methodText.substring(
                            (int) compilation.start(methodUnit, returned), (int) compilation.end(methodUnit, returned)),
                    methodIndentation.isEmpty()
                            ? Names.indentationBefore(methodText, (int) compilation.start(methodUnit, finalReturn))
                            : methodIndentation,
                    indentation);
            Tree parent = callPath.getParentPath().getLeaf();
            boolean bare = returned instanceof IdentifierTree
                    || returned instanceof LiteralTree
                    || returned instanceof ParenthesizedTree
                    || returned instanceof MethodInvocationTree
                    || returned instanceof MemberSelectTree
                    || parent instanceof ReturnTree
                    || parent instanceof ExpressionStatementTree
                    || (parent instanceof VariableTree v && v.getInitializer() == call);
            if (!before.isEmpty()) {
                edits.add(TextEdit.insert(file, statementStart, before.toString()));
            }
            edits.add(new TextEdit(file, callStart, callEnd, bare ? returnedText : "(" + returnedText + ")"));
            bodyStartInResult = statementStart + parametersLength;
            bodyLengthInResult = before.length() - parametersLength;
            returnedStartInResult = callStart + before.length() + (bare ? 0 : 1);
            returnedLengthInResult = returnedText.length();
        }
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        List<TextEdit> imports = typeNames.imports();
        edits.addAll(imports);
        int importsLength =
                imports.stream().mapToInt(edit -> edit.newText().length()).sum();
        bodyStartInResult += importsLength;
        returnedStartInResult += importsLength;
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
        CopiedCode original = CopiedCode.original(compilation, e -> isDeclaredIn(e, method), callersOwnVariables);
        CopiedCode edited = CopiedCode.edited(verification);
        List<String> meaning = new ArrayList<>();
        if (!leading.isEmpty()) {
            meaning.addAll(original.meaningOf(
                    methodFile,
                    compilation.start(methodUnit, leading.getFirst()),
                    compilation.end(methodUnit, leading.getLast())));
        }
        List<String> meaningInResult =
                new ArrayList<>(edited.meaningOf(file, bodyStartInResult, bodyStartInResult + bodyLengthInResult));
        if (finalReturn != null) {
            meaning.addAll(original.meaningOf(
                    methodFile,
                    compilation.start(methodUnit, finalReturn.getExpression()),
                    compilation.end(methodUnit, finalReturn.getExpression())));
            meaningInResult.addAll(
                    edited.meaningOf(file, returnedStartInResult, returnedStartInResult + returnedLengthInResult));
        }
        if (!meaning.equals(meaningInResult)) {
            return refuse(
                    RefusalCodes.BINDING_WOULD_CHANGE,
                    "A name in the body would refer to a different declaration, or an expression would have a different type, at the call.",
                    file,
                    callStart);
        }
        return Results.success(compilation, edits);
    }

    /** The call initializes the method's class, which the inlined body would not do. */
    private static Outcome checkCallInitializesNothing(
            Compilation compilation, ExecutableElement method, TreePath callPath, String file, int callStart) {
        TypeElement callee = (TypeElement) method.getEnclosingElement();
        boolean isAlreadyInitialized = enclosingClass(compilation, callPath) instanceof TypeElement caller
                && (caller.equals(callee)
                        || (callee.getKind().isClass()
                                && new SourceTypes(compilation)
                                        .supertypes(caller)
                                        .contains(callee)));
        String problem = isAlreadyInitialized ? null : new StaticInitialization(compilation).problem(callee);
        return problem == null
                ? null
                : refuse(
                        RefusalCodes.STATIC_INITIALIZATION,
                        "The call initializes " + callee.getSimpleName() + ", whose static initialization " + problem
                                + "; the inlined body might not.",
                        file,
                        callStart);
    }

    /**
     * The parameters that need no new local, because the argument is a local of the caller with the same name and type,
     * whose value the body can use as it is: nothing changes it from where the arguments are evaluated to the end of
     * the body.
     */
    private static Map<Element, Element> callersOwnVariables(
            Compilation compilation, ExecutableElement method, TreePath callPath) {
        Support support = new Support(compilation);
        List<? extends ExpressionTree> arguments = ((MethodInvocationTree) callPath.getLeaf()).getArguments();
        List<Element> assigned = arguments.stream()
                .flatMap(argument -> support.assignedLocals(new TreePath(callPath, argument)).stream())
                .toList();
        Map<Element, Element> variables = new HashMap<>();
        for (int i = 0; i < Math.min(arguments.size(), method.getParameters().size()); i++) {
            VariableElement parameter = method.getParameters().get(i);
            if (arguments.get(i) instanceof IdentifierTree name
                    && name.getName().contentEquals(parameter.getSimpleName())
                    && compilation.trees.getElement(new TreePath(callPath, name)) instanceof VariableElement variable
                    && variable.getKind() != ElementKind.FIELD
                    && variable.getKind() != ElementKind.ENUM_CONSTANT
                    // In the body, a constant could make a larger expression one, which the parameter does not.
                    && variable.getConstantValue() == null
                    && compilation.types.isSameType(variable.asType(), parameter.asType())
                    && !assigned.contains(variable)
                    && support.isNeverReassigned(parameter)) {
                variables.put(parameter, variable);
            }
        }
        return variables;
    }

    /** Whether the value of the call goes to a variable of its type, or a member of that type is used. */
    private static boolean isAssignedToItsType(Compilation compilation, TreePath call) {
        TreePath parent = call.getParentPath();
        return switch (parent.getLeaf()) {
            case VariableTree variable ->
                compilation.types.isSameType(
                        compilation.trees.getElement(parent).asType(), compilation.trees.getTypeMirror(call));
            case MemberSelectTree select -> true;
            default -> false;
        };
    }

    private static boolean isDeclaredIn(Element element, ExecutableElement method) {
        for (Element e = element.getEnclosingElement(); e != null; e = e.getEnclosingElement()) {
            if (e.equals(method)) {
                return true;
            }
        }
        return false;
    }

    private static String reindent(String text, String from, String to) {
        StringBuilder result = new StringBuilder();
        boolean first = true;
        for (String line : text.split("\n", -1)) {
            if (!first) {
                result.append('\n');
                result.append(line.startsWith(from) ? to + line.substring(from.length()) : line);
            } else {
                result.append(line);
            }
            first = false;
        }
        return result.toString();
    }

    private static String checkBody(
            Compilation compilation,
            TreePath methodPath,
            MethodTree methodTree,
            ReturnTree finalReturn,
            String methodText,
            CompilationUnitTree methodUnit) {
        String bodyText = methodText.substring((int) compilation.start(methodUnit, methodTree.getBody()), (int)
                compilation.end(methodUnit, methodTree.getBody()));
        if (bodyText.contains("\"\"\"")) {
            return "The body has a text block, which can't be re-indented.";
        }
        String[] problem = new String[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitReturn(ReturnTree node, Void unused) {
                if (node != finalReturn) {
                    problem[0] = "The body returns before its end.";
                }
                return super.visitReturn(node, unused);
            }

            @Override
            public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
                problem[0] = "The body creates a closure.";
                return null;
            }

            @Override
            public Void visitMemberReference(MemberReferenceTree node, Void unused) {
                problem[0] = "The body has a method reference, which would create another object than the method's.";
                return null;
            }

            @Override
            public Void visitClass(ClassTree node, Void unused) {
                problem[0] = "The body declares a class.";
                return null;
            }

            @Override
            public Void visitNewClass(NewClassTree node, Void unused) {
                if (node.getClassBody() != null) {
                    problem[0] = "The body creates an anonymous class.";
                }
                return super.visitNewClass(node, unused);
            }
        }.scan(new TreePath(methodPath, methodTree.getBody()), null);
        return problem[0];
    }

    /** Names the body uses that are not its own, which must mean the same thing at the call. */
    private static String freeNameProblem(
            Compilation compilation,
            TreePath methodPath,
            MethodTree methodTree,
            TreePath callerMethod,
            String file,
            String methodFile) {
        Element callee = enclosingClass(compilation, methodPath);
        Element caller = enclosingClass(compilation, callerMethod);
        boolean sameClass = callee != null && callee.equals(caller);
        boolean sameFile = file.equals(methodFile);
        String[] problem = new String[1];
        long callerStart = compilation.start(callerMethod.getCompilationUnit(), callerMethod.getLeaf());
        long callerEnd = compilation.end(callerMethod.getCompilationUnit(), callerMethod.getLeaf());
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                Element element = compilation.trees.getElement(getCurrentPath());
                if (element == null
                        || node.getName().contentEquals("this")
                        || node.getName().contentEquals("super")) {
                    return null;
                }
                boolean own = false;
                for (Element e = element; e != null; e = e.getEnclosingElement()) {
                    if (e.equals(compilation.trees.getElement(methodPath))) {
                        own = true;
                    }
                }
                if (own) {
                    return null;
                }
                if (element instanceof TypeElement type) {
                    boolean javaLang = type.getQualifiedName().toString().startsWith("java.lang.")
                            && !type.getQualifiedName().toString().substring(10).contains(".");
                    if (!sameFile && !javaLang) {
                        problem[0] = "The body names the type " + type.getSimpleName()
                                + ", which may mean something else in the calling file.";
                    }
                } else if (element.getKind() == ElementKind.PACKAGE) {
                    return null;
                } else {
                    if (!sameClass) {
                        problem[0] = "The body uses " + node.getName()
                                + " from its own class, which may not be visible, or may mean something else, at the call.";
                    } else if (element.getKind() == ElementKind.FIELD
                            && Names.written(
                                    compilation,
                                    file,
                                    callerStart,
                                    callerEnd,
                                    node.getName().toString())) {
                        problem[0] = "The calling method also uses the name " + node.getName()
                                + ", which a local might hide.";
                    }
                }
                return null;
            }
        }.scan(new TreePath(methodPath, methodTree.getBody()), null);
        return problem[0];
    }

    private static Element enclosingClass(Compilation compilation, TreePath path) {
        for (TreePath p = path; p != null; p = p.getParentPath()) {
            if (p.getLeaf() instanceof ClassTree) {
                return compilation.trees.getElement(p);
            }
        }
        return null;
    }

    private static Outcome refuse(String code, String message, String file, int at) {
        return Outcome.refuse(code, message, file, at, at);
    }
}
