package io.github.riktigrefactor.java.extractobject;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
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
import io.github.riktigrefactor.java.analysis.Hierarchy;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.OutsideVisibility;
import io.github.riktigrefactor.java.analysis.ParameterAnnotations;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.Roles;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;

/**
 * Groups some parameters of a method into a new nested record (Introduce Parameter Object). The record is declared after
 * the method; the method receives the record, copies its components into locals of the old parameters' names, and every
 * call builds the record from the grouped arguments. The cursor is on the method's declaration.
 */
public final class ExtractObjectFromArguments {
    private ExtractObjectFromArguments() {}

    public static Outcome run(
            Map<String, String> sources,
            String file,
            int cursor,
            List<String> grouped,
            String typeName,
            String parameterName) {
        return run(sources, file, cursor, grouped, typeName, parameterName, false);
    }

    /** The deliberately naive version: builds the record at the first grouped argument without checking the order. */
    public static Outcome runNaive(
            Map<String, String> sources,
            String file,
            int cursor,
            List<String> grouped,
            String typeName,
            String parameterName) {
        return run(sources, file, cursor, grouped, typeName, parameterName, true);
    }

    private static Outcome run(
            Map<String, String> sources,
            String file,
            int cursor,
            List<String> grouped,
            String typeName,
            String givenParameterName,
            boolean naive) {
        String parameterName = givenParameterName != null
                ? givenParameterName
                : typeName.isEmpty() ? typeName : Character.toLowerCase(typeName.charAt(0)) + typeName.substring(1);
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Compilation compilation = prepared.compilation();
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        String text = sources.get(file);
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree node, Void unused) {
                long end =
                        node.getBody() == null ? compilation.end(unit, node) : compilation.start(unit, node.getBody());
                if (compilation.start(unit, node) <= cursor && cursor < end) {
                    found[0] = getCurrentPath();
                }
                return super.visitMethod(node, unused);
            }
        }.scan(new TreePath(unit), null);
        if (found[0] == null
                || !(compilation.trees.getElement(found[0]) instanceof ExecutableElement method)
                || method.getKind() != ElementKind.METHOD) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL, "The cursor is not on a method declaration.", file, cursor, cursor);
        }
        TreePath methodPath = found[0];
        MethodTree methodTree = (MethodTree) methodPath.getLeaf();
        int methodStart = (int) compilation.start(unit, methodTree);
        int methodEnd = (int) compilation.end(unit, methodTree);
        if (methodTree.getBody() == null) {
            return refuse(RefusalCodes.DYNAMIC_DISPATCH, "The method has no body.", file, methodStart);
        }
        List<Integer> indexes = new ArrayList<>();
        for (String name : grouped) {
            int index = -1;
            for (int i = 0; i < method.getParameters().size(); i++) {
                if (method.getParameters().get(i).getSimpleName().contentEquals(name)) {
                    index = i;
                }
            }
            if (index < 0 || indexes.contains(index)) {
                return refuse(
                        RefusalCodes.INVALID_SELECTION,
                        "'" + name + "' is not a distinct parameter of the method.",
                        file,
                        methodStart);
            }
            indexes.add(index);
        }
        indexes.sort(Integer::compare);
        if (indexes.isEmpty()) {
            return refuse(RefusalCodes.INVALID_SELECTION, "No parameters were chosen.", file, methodStart);
        }
        List<? extends VariableTree> parameters = methodTree.getParameters();
        if (!naive) {
            Outcome refusal = checkMethod(
                    compilation,
                    method,
                    methodTree,
                    parameters,
                    indexes,
                    file,
                    methodStart,
                    text,
                    unit,
                    typeName,
                    parameterName);
            if (refusal != null) {
                return refusal;
            }
        }
        Calls.Result calls = Calls.of(compilation, method);
        if (!naive && calls.other() != null) {
            return refuse(
                    RefusalCodes.UNFOLLOWABLE_REFERENCE,
                    "The method is used other than by calling it.",
                    calls.other().file(),
                    (int) calls.other().start());
        }
        List<List<Integer>> runs = runsOf(indexes);
        List<TextEdit> edits = new ArrayList<>();
        // Declaration.
        for (int r = 0; r < runs.size(); r++) {
            int first = runs.get(r).getFirst();
            int last = runs.get(r).getLast();
            if (r == 0) {
                edits.add(new TextEdit(
                        file,
                        (int) compilation.start(unit, parameters.get(first)),
                        (int) compilation.end(unit, parameters.get(last)),
                        typeName + " " + parameterName));
            } else {
                edits.add(new TextEdit(
                        file,
                        (int) compilation.end(unit, parameters.get(first - 1)),
                        (int) compilation.end(unit, parameters.get(last)),
                        ""));
            }
        }
        String bodyIndentation;
        if (methodTree.getBody().getStatements().isEmpty()) {
            String methodIndentation = Names.indentationBefore(text, methodStart);
            bodyIndentation = (methodIndentation == null ? "" : methodIndentation) + "    ";
        } else {
            bodyIndentation = Names.indentationBefore(text, (int)
                    compilation.start(unit, methodTree.getBody().getStatements().getFirst()));
            if (bodyIndentation == null) {
                return refuse(
                        RefusalCodes.NO_STATEMENT_CONTEXT,
                        "The first statement shares its line with the opening brace.",
                        file,
                        methodStart);
            }
        }
        StringBuilder prologue = new StringBuilder();
        for (int index : indexes) {
            VariableTree parameter = parameters.get(index);
            prologue.append("\n")
                    .append(bodyIndentation)
                    .append(new ParameterAnnotations(compilation, compilation.trees.getPath(method), parameter)
                            .declarationOfALocal())
                    .append(" = ")
                    .append(parameterName)
                    .append('.')
                    .append(parameter.getName())
                    .append("();");
        }
        edits.add(TextEdit.insert(file, (int) compilation.start(unit, methodTree.getBody()) + 1, prologue.toString()));
        String methodIndentation = Names.indentationBefore(text, methodStart);
        if (methodIndentation == null) {
            return refuse(
                    RefusalCodes.NO_STATEMENT_CONTEXT,
                    "The method shares its line with other code.",
                    file,
                    methodStart);
        }
        String access = method.getModifiers().contains(Modifier.PUBLIC)
                ? "public "
                : method.getModifiers().contains(Modifier.PROTECTED)
                        ? "protected "
                        : method.getModifiers().contains(Modifier.PRIVATE) ? "private " : "";
        StringBuilder components = new StringBuilder();
        for (int index : indexes) {
            VariableTree parameter = parameters.get(index);
            if (!components.isEmpty()) {
                components.append(", ");
            }
            components
                    .append(new ParameterAnnotations(compilation, compilation.trees.getPath(method), parameter)
                            .forARecordComponent())
                    .append(text, (int) compilation.start(unit, parameter.getType()), (int)
                            compilation.end(unit, parameter.getType()))
                    .append(' ')
                    .append(parameter.getName());
        }
        edits.add(TextEdit.insert(
                file,
                methodEnd,
                "\n\n" + methodIndentation + access + "record " + typeName + "(" + components + ") {}"));
        // Calls.
        for (Calls.Site site : calls.calls()) {
            MethodInvocationTree call = (MethodInvocationTree) site.invocation().getLeaf();
            CompilationUnitTree callUnit = site.invocation().getCompilationUnit();
            String callText = sources.get(site.file());
            List<? extends ExpressionTree> arguments = call.getArguments();
            if (arguments.size() != parameters.size()) {
                return refuse(
                        RefusalCodes.UNFOLLOWABLE_REFERENCE, "A call does not pass every parameter.", site.file(), (int)
                                compilation.start(callUnit, call));
            }
            if (!naive) {
                for (int b = indexes.getFirst() + 1; b < indexes.getLast(); b++) {
                    if (indexes.contains(b)) {
                        continue;
                    }
                    for (int g : indexes) {
                        if (g > b
                                && !new Support(compilation)
                                        .areIndependent(
                                                new TreePath(site.invocation(), arguments.get(b)),
                                                new TreePath(site.invocation(), arguments.get(g)))) {
                            return refuse(
                                    RefusalCodes.EVALUATION_ORDER,
                                    "An argument between the grouped ones would be evaluated after a grouped argument that may depend on it.",
                                    site.file(),
                                    (int) compilation.start(callUnit, arguments.get(b)));
                        }
                    }
                }
            }
            String recordName = typeName;
            if (!isInside(site.invocation(), compilation, method.getEnclosingElement())) {
                recordName = ((javax.lang.model.element.TypeElement) method.getEnclosingElement()).getQualifiedName()
                        + "." + typeName;
            }
            StringBuilder construction = new StringBuilder("new " + recordName + "(");
            for (int index : indexes) {
                if (index != indexes.getFirst()) {
                    construction.append(", ");
                }
                construction.append(callText, (int) compilation.start(callUnit, arguments.get(index)), (int)
                        compilation.end(callUnit, arguments.get(index)));
            }
            construction.append(')');
            for (int r = 0; r < runs.size(); r++) {
                int first = runs.get(r).getFirst();
                int last = runs.get(r).getLast();
                int start = r == 0
                        ? (int) compilation.start(callUnit, arguments.get(first))
                        : (int) compilation.end(callUnit, arguments.get(first - 1));
                int end = (int) compilation.end(callUnit, arguments.get(last));
                edits.add(new TextEdit(site.file(), start, end, r == 0 ? construction.toString() : ""));
            }
        }
        if (naive) {
            return new Outcome.Success(edits, List.of());
        }
        Bindings original = Bindings.of(compilation, Map.of());
        String methodKey = original.elementKey(method);
        List<String> keys = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int index : indexes) {
            keys.add(original.elementKey(method.getParameters().get(index)));
            names.add(method.getParameters().get(index).getSimpleName().toString());
        }
        Verification verification = Verification.verify(
                compilation,
                edits,
                true,
                error -> String.valueOf(error.getCode()).startsWith("compiler.err.already.defined")
                        ? RefusalCodes.CONFLICTING_DECLARATION
                        : RefusalCodes.WOULD_INTRODUCE_ERRORS,
                Verification.Mode.STRUCTURAL,
                old -> {
                    if (Verification.elementIs(old.binding(), methodKey)) {
                        return methodKey + Verification.ANY_TYPE;
                    }
                    String binding = old.binding();
                    for (int i = 0; i < keys.size(); i++) {
                        binding = Verification.replaceElement(
                                binding, keys.get(i), "inserted LOCAL_VARIABLE " + names.get(i));
                    }
                    return binding;
                });
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        List<Warning> warnings = new ArrayList<>();
        for (int index : indexes) {
            warnings.addAll(
                    new ParameterAnnotations(compilation, compilation.trees.getPath(method), parameters.get(index))
                            .warnings());
        }
        warnings.addAll(OutsideVisibility.warnings(
                compilation, List.of(method), "which now takes a " + typeName + " in place of some parameters."));
        return Results.success(compilation, edits, warnings);
    }

    /** Whether the call is written inside the class, where the nested record can be named without qualification. */
    private static boolean isInside(TreePath call, Compilation compilation, javax.lang.model.element.Element type) {
        for (TreePath path = call; path != null; path = path.getParentPath()) {
            if (path.getLeaf() instanceof ClassTree && type.equals(compilation.trees.getElement(path))) {
                return true;
            }
        }
        return false;
    }

    private static List<List<Integer>> runsOf(List<Integer> indexes) {
        List<List<Integer>> runs = new ArrayList<>();
        for (int index : indexes) {
            if (!runs.isEmpty() && runs.getLast().getLast() == index - 1) {
                runs.getLast().add(index);
            } else {
                runs.add(new ArrayList<>(List.of(index)));
            }
        }
        return runs;
    }

    private static Outcome checkMethod(
            Compilation compilation,
            ExecutableElement method,
            MethodTree methodTree,
            List<? extends VariableTree> parameters,
            List<Integer> indexes,
            String file,
            int at,
            String text,
            CompilationUnitTree unit,
            String typeName,
            String parameterName) {
        Outcome signatureRefusal = Roles.refusalToChange(compilation, method, file, at);
        if (signatureRefusal != null) {
            return signatureRefusal;
        }
        Outcome dynamicAccess =
                DynamicAccess.refusal(compilation, Set.of(method.getSimpleName().toString()));
        if (dynamicAccess != null) {
            return dynamicAccess;
        }
        if (method.isVarArgs()) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The method has a varargs parameter.", file, at);
        }
        Hierarchy.Result hierarchy = new Hierarchy(compilation).of(method);
        if (hierarchy.methods().size() != 1 || hierarchy.externalOverridden() != null) {
            return refuse(
                    RefusalCodes.DYNAMIC_DISPATCH,
                    "The method overrides, or is overridden by, another method.",
                    file,
                    at);
        }
        List<String> typeVariables = new ArrayList<>();
        method.getTypeParameters()
                .forEach(p -> typeVariables.add(p.getSimpleName().toString()));
        for (var e = method.getEnclosingElement(); e != null; e = e.getEnclosingElement()) {
            if (e instanceof javax.lang.model.element.TypeElement type) {
                type.getTypeParameters()
                        .forEach(p -> typeVariables.add(p.getSimpleName().toString()));
            }
        }
        for (int index : indexes) {
            VariableTree parameter = parameters.get(index);
            Outcome annotationRefusal =
                    new ParameterAnnotations(compilation, compilation.trees.getPath(method), parameter).refusal();
            if (annotationRefusal != null) {
                return annotationRefusal;
            }
            String type = text.substring((int) compilation.start(unit, parameter.getType()), (int)
                    compilation.end(unit, parameter.getType()));
            for (String variable : typeVariables) {
                if (Pattern.compile("\\b" + Pattern.quote(variable) + "\\b")
                        .matcher(type)
                        .find()) {
                    return refuse(
                            RefusalCodes.TYPE_PARAMETERS, "A grouped parameter's type uses a type variable.", file, at);
                }
            }
        }
        for (String name : List.of(typeName, parameterName)) {
            if (!SourceVersion.isIdentifier(name)
                    || SourceVersion.isKeyword(name)
                    || "var".equals(name)
                    || "record".equals(name)) {
                return refuse(RefusalCodes.INVALID_IDENTIFIER, "'" + name + "' is not a valid name.", file, at);
            }
        }
        if (Names.mayClashWithGeneratedName(typeName)) {
            return refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The compiler uses `$` in the names it generates, which '" + typeName + "' could clash with.",
                    file,
                    at);
        }
        if (Names.writtenAnywhere(compilation, typeName)) {
            return refuse(
                    RefusalCodes.CONFLICTING_DECLARATION,
                    "The name '" + typeName + "' is already used in the workspace.",
                    file,
                    at);
        }
        if (Names.written(
                compilation,
                file,
                compilation.start(unit, methodTree),
                compilation.end(unit, methodTree),
                parameterName)) {
            return refuse(
                    RefusalCodes.CONFLICTING_DECLARATION,
                    "The name '" + parameterName + "' is already used in the method.",
                    file,
                    at);
        }
        return null;
    }

    private static Outcome refuse(String code, String message, String file, int at) {
        return Outcome.refuse(code, message, file, at, at);
    }
}
