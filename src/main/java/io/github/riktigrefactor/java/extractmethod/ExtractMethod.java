package io.github.riktigrefactor.java.extractmethod;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Scope;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refusal;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.analysis.Verification;
import io.github.riktigrefactor.java.extraction.Captures;
import io.github.riktigrefactor.java.extraction.Selection;
import io.github.riktigrefactor.java.extraction.SelectionPreconditions;
import io.github.riktigrefactor.java.extraction.TailReturn;
import io.github.riktigrefactor.java.extraction.TypeVariables;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/**
 * Moves a selected expression, or whole statements of one block, into a new private method declared after the
 * enclosing method, and calls it where the selection was. It is Extract Non-capturing Lambda / IIFE with a name and a
 * new home: the selection, its preconditions and its data flow are the same.
 */
public final class ExtractMethod {
    private static final SelectionPreconditions.FunctionWording METHOD =
            new SelectionPreconditions.FunctionWording("a method", "the new method");
    private static final Set<String> RESTRICTED_IDENTIFIERS =
            Set.of("var", "yield", "record", "sealed", "permits", "when", "_");

    /** Method names that the runtime, the launcher or a common test framework looks up. */
    private static final Set<String> NAMES_WITH_A_ROLE = Set.of(
            "main",
            "premain",
            "agentmain",
            "writeObject",
            "readObject",
            "readObjectNoData",
            "writeReplace",
            "readResolve",
            "finalize",
            "setUp",
            "tearDown",
            "suite");

    /** Annotations of the enclosing method that are known not to change how its body is compiled or run. */
    private static final Set<String> ANNOTATIONS_THAT_DO_NOT_CHANGE_THE_BODY =
            Set.of("java.lang.Override", "java.lang.Deprecated", "java.lang.SuppressWarnings", "java.lang.SafeVarargs");

    /** Not a refusal code users see: the static form did not compile because the selection needs an instance. */
    private static final String NEEDS_INSTANCE = "needs-instance (internal)";

    private final Compilation compilation;
    private final String file;
    private final Selection selection;
    private final String newName;
    private final String resultRecordName;
    private final CompilationUnitTree unit;
    private final String text;
    private final String lineBreak;
    private final Captures captures;
    private final TreePath enclosingMethod;

    private ExtractMethod(Compilation compilation, String file, Selection selection, String newName) {
        this.compilation = compilation;
        this.file = file;
        this.selection = selection;
        this.newName = newName;
        this.resultRecordName =
                newName.isEmpty() ? "Result" : newName.substring(0, 1).toUpperCase() + newName.substring(1) + "Result";
        this.unit = compilation.unitsByFile.get(file);
        this.text = compilation.sources.get(file);
        this.lineBreak = text.contains("\r\n") ? "\r\n" : "\n";
        this.captures = Captures.analyze(compilation, file, selection);
        this.enclosingMethod = findEnclosingMethod();
    }

    public static Outcome run(Map<String, String> sources, String file, int start, int end, String newName) {
        return run(sources, file, start, end, newName, false);
    }

    /** The deliberately naive Extract Method: moves the selection with no precondition checks and no verification. */
    public static Outcome runNaive(Map<String, String> sources, String file, int start, int end, String newName) {
        return run(sources, file, start, end, newName, true);
    }

    private static Outcome run(
            Map<String, String> sources, String file, int start, int end, String newName, boolean naive) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        Selection selection = Selection.find(prepared.compilation(), file, start, end);
        if (selection == null) {
            return Outcome.refuse(
                    RefusalCodes.INVALID_SELECTION,
                    "The selection is not exactly one expression, or whole statements of one block.",
                    file,
                    start,
                    end,
                    "Select a complete expression, or complete statements from the same block.");
        }
        return new ExtractMethod(prepared.compilation(), file, selection, newName).extract(naive);
    }

    private Outcome extract(boolean naive) {
        if (!naive) {
            Outcome refusal = new SelectionPreconditions(compilation, file, selection, METHOD).refusal(captures);
            if (refusal == null) {
                refusal = checkPlace();
            }
            if (refusal == null) {
                refusal = checkName(newName, "method");
            }
            if (refusal == null) {
                refusal = checkAnnotationsOfEnclosingMethod();
            }
            if (refusal == null) {
                refusal = checkNoFinalFieldIsAssigned();
            }
            if (refusal == null) {
                refusal = checkNoLocalTypeIsUsed();
            }
            if (refusal != null) {
                return refusal;
            }
        }
        if (enclosingMethod == null) {
            return refusePlace("The selection is not in the body of a method or constructor.");
        }
        boolean usesInstance =
                captures.usesThis() || !captures.superUses.isEmpty() || !captures.outerInstanceMembers.isEmpty();
        boolean enclosingMethodIsStatic = ((MethodTree) enclosingMethod.getLeaf())
                .getModifiers()
                .getFlags()
                .contains(Modifier.STATIC);
        if (!naive && !enclosingMethodIsStatic && selectionDeclaresAClass()) {
            // A class declared where there is a 'this' can hold it, and Java serialization writes what it holds.
            usesInstance = true;
        }
        Outcome outcome = attemptWithShortOrQualifiedTypes(usesInstance, naive);
        if (isRefusedWith(outcome, NEEDS_INSTANCE) && !usesInstance && !enclosingMethodIsStatic) {
            // Something in the selection needs an instance without naming one, such as creating an inner class.
            outcome = attemptWithShortOrQualifiedTypes(true, naive);
        }
        if (outcome instanceof Outcome.Refused refused && isRefusedWith(outcome, NEEDS_INSTANCE)) {
            Refusal reason = refused.reason();
            return new Outcome.Refused(new Refusal(
                    RefusalCodes.WOULD_INTRODUCE_ERRORS,
                    reason.message(),
                    reason.file(),
                    reason.start(),
                    reason.end()));
        }
        return outcome;
    }

    private static boolean isRefusedWith(Outcome outcome, String code) {
        return outcome instanceof Outcome.Refused refused
                && refused.reason().code().equals(code);
    }

    private Outcome refuse(String code, String message) {
        return Outcome.refuse(code, message, file, selection.start(), selection.end());
    }

    private Outcome refuse(String code, String message, String suggestion) {
        return Outcome.refuse(code, message, file, selection.start(), selection.end(), suggestion);
    }

    private Outcome refusePlace(String message) {
        return refuse(
                RefusalCodes.UNSUPPORTED_PLACE,
                message
                        + " Extract Method works in the body of a method or constructor of a top-level or member class, enum or record, and in a lambda there.");
    }

    // ---- Where the selection is ----

    private TreePath findEnclosingMethod() {
        for (TreePath path = selection.roots().getFirst().getParentPath(); path != null; path = path.getParentPath()) {
            if (path.getLeaf() instanceof ClassTree) {
                return null;
            }
            if (path.getLeaf() instanceof MethodTree) {
                return path;
            }
        }
        return null;
    }

    private Outcome checkPlace() {
        if (enclosingMethod == null) {
            return refusePlace("The selection is in a field initializer or an initializer block.");
        }
        MethodTree method = (MethodTree) enclosingMethod.getLeaf();
        if (method.getBody() == null || selection.start() < compilation.start(unit, method.getBody())) {
            return refusePlace("The selection is not in the body of the method.");
        }
        Tree.Kind classKind = enclosingMethod.getParentPath().getLeaf().getKind();
        if (classKind != Tree.Kind.CLASS && classKind != Tree.Kind.ENUM && classKind != Tree.Kind.RECORD) {
            return refusePlace("The selection is in an interface or an annotation interface.");
        }
        Element type = compilation.trees.getElement(enclosingMethod.getParentPath());
        while (type instanceof TypeElement typeElement) {
            NestingKind nesting = typeElement.getNestingKind();
            if (nesting != NestingKind.TOP_LEVEL && nesting != NestingKind.MEMBER) {
                return refusePlace("The selection is in an anonymous or local class (or a class nested in one).");
            }
            type = typeElement.getEnclosingElement();
        }
        if (!(type instanceof PackageElement)) {
            return refusePlace("The class of the selection can't be found.");
        }
        if (method.getName().contentEquals("<init>")) {
            for (StatementTree statement : method.getBody().getStatements()) {
                if (isExplicitConstructorCall(statement) && selection.start() < compilation.end(unit, statement)) {
                    return refusePlace(
                            "The selection is in, or before, the constructor's call of `this(...)` or `super(...)`, where the object can't be used yet.");
                }
            }
        }
        return null;
    }

    private static boolean isExplicitConstructorCall(StatementTree statement) {
        if (!(statement instanceof ExpressionStatementTree expressionStatement)
                || !(expressionStatement.getExpression() instanceof MethodInvocationTree call)) {
            return false;
        }
        return switch (call.getMethodSelect()) {
            case IdentifierTree name ->
                name.getName().contentEquals("this") || name.getName().contentEquals("super");
            case MemberSelectTree select -> select.getIdentifier().contentEquals("super");
            default -> false;
        };
    }

    private Outcome checkAnnotationsOfEnclosingMethod() {
        MethodTree method = (MethodTree) enclosingMethod.getLeaf();
        for (AnnotationTree annotation : method.getModifiers().getAnnotations()) {
            Element type =
                    compilation.trees.getElement(TreePath.getPath(enclosingMethod, annotation.getAnnotationType()));
            String name = type instanceof TypeElement typeElement
                    ? typeElement.getQualifiedName().toString()
                    : annotation.getAnnotationType().toString();
            if (!ANNOTATIONS_THAT_DO_NOT_CHANGE_THE_BODY.contains(name)) {
                return refuse(
                        RefusalCodes.UNKNOWN_ANNOTATION,
                        "The enclosing method has the annotation @" + name
                                + ", which the tool does not know; it might change how the method's body is compiled or run, and the new method would not have it.");
            }
        }
        return null;
    }

    private Outcome checkNoFinalFieldIsAssigned() {
        Outcome[] refusal = new Outcome[1];
        for (TreePath root : selection.roots()) {
            new TreePathScanner<Void, Void>() {
                private void check() {
                    Element element = compilation.trees.getElement(getCurrentPath());
                    if (refusal[0] == null
                            && element != null
                            && element.getKind() == ElementKind.FIELD
                            && element.getModifiers().contains(Modifier.FINAL)
                            && Support.isWrite(getCurrentPath())) {
                        refusal[0] = refuse(
                                RefusalCodes.ASSIGNS_FINAL_FIELD,
                                "The selection assigns the final field '" + element.getSimpleName()
                                        + "', which only a constructor or an initializer may do.");
                    }
                }

                @Override
                public Void visitIdentifier(IdentifierTree tree, Void unused) {
                    check();
                    return super.visitIdentifier(tree, unused);
                }

                @Override
                public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
                    check();
                    return super.visitMemberSelect(tree, unused);
                }
            }.scan(root, null);
        }
        return refusal[0];
    }

    private boolean selectionDeclaresAClass() {
        boolean[] found = new boolean[1];
        for (TreePath root : selection.roots()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitClass(ClassTree tree, Void unused) {
                    found[0] = true;
                    return null;
                }
            }.scan(root, null);
        }
        return found[0];
    }

    private Outcome checkNoLocalTypeIsUsed() {
        Outcome[] refusal = new Outcome[1];
        for (TreePath root : selection.roots()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitIdentifier(IdentifierTree tree, Void unused) {
                    Element element = compilation.trees.getElement(getCurrentPath());
                    if (refusal[0] == null
                            && element instanceof TypeElement type
                            && type.getNestingKind() == NestingKind.LOCAL
                            && !captures.isDeclaredInsideSelection(type)) {
                        refusal[0] = refuse(
                                RefusalCodes.USES_LOCAL_TYPE,
                                "The selection uses '" + tree.getName()
                                        + "', a class declared in the enclosing method, which the new method could not see.");
                    }
                    return super.visitIdentifier(tree, unused);
                }
            }.scan(root, null);
        }
        return refusal[0];
    }

    // ---- The new names ----

    /** Refuses a name that is not valid, has a role by convention, or is declared or used where the new member is visible. */
    private Outcome checkName(String name, String kindOfMember) {
        if (!SourceVersion.isIdentifier(name)
                || SourceVersion.isKeyword(name)
                || RESTRICTED_IDENTIFIERS.contains(name)) {
            return refuse(
                    RefusalCodes.INVALID_IDENTIFIER,
                    "'" + name + "' is not a valid Java identifier, or is a keyword or restricted identifier.");
        }
        if (NAMES_WITH_A_ROLE.contains(name) || name.startsWith("test")) {
            return refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "A method named '" + name
                            + "' can be looked up by name (by the launcher, serialization, finalization or a test framework).",
                    "Choose another name.");
        }
        if (name.contains("$")) {
            return refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The name '" + name + "' contains '$', which the compiler uses in the names it generates.",
                    "Choose another name.");
        }
        // The new member is private, so only its top-level class can see it; the whole file is searched, which
        // also covers the imports.
        for (Token token : compilation.tokensByFile.get(file)) {
            if (token.isIdentifier(name)) {
                return Outcome.refuse(
                        RefusalCodes.CONFLICTING_DECLARATION,
                        "The name '" + name + "' is already written in the file; adding a " + kindOfMember
                                + " of that name could change what it means.",
                        file,
                        token.start(),
                        token.end(),
                        "Choose a name that the file does not use.");
            }
        }
        TreePath topLevelType = enclosingMethod;
        while (topLevelType.getParentPath().getLeaf() != unit) {
            topLevelType = topLevelType.getParentPath();
        }
        Outcome[] refusal = new Outcome[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitClass(ClassTree tree, Void unused) {
                if (refusal[0] == null
                        && compilation.trees.getElement(getCurrentPath()) instanceof TypeElement type
                        && hasMemberNamed(type, name)) {
                    refusal[0] = refuse(
                            RefusalCodes.NAME_IN_HIERARCHY,
                            "'" + type.getSimpleName() + "' declares or inherits a member named '" + name + "'; a new "
                                    + kindOfMember + " of that name could hide or overload it.",
                            "Choose another name.");
                }
                return super.visitClass(tree, unused);
            }
        }.scan(topLevelType, null);
        if (refusal[0] != null) {
            return refusal[0];
        }
        refusal[0] = checkNoSubclassHasMemberNamed(name, kindOfMember);
        if (refusal[0] != null) {
            return refusal[0];
        }
        for (ImportTree importTree : unit.getImports()) {
            if (importTree.isStatic()
                    && importTree.getQualifiedIdentifier() instanceof MemberSelectTree select
                    && select.getIdentifier().contentEquals("*")
                    && compilation.trees.getElement(TreePath.getPath(unit, select.getExpression()))
                            instanceof TypeElement imported
                    && hasMemberNamed(imported, name)) {
                return refuse(
                        RefusalCodes.CONFLICTING_DECLARATION,
                        "The static import of " + imported.getQualifiedName() + ".* provides the name '" + name + "'.",
                        "Choose another name.");
            }
        }
        for (Scope scope = compilation.trees.getScope(selection.roots().getFirst());
                scope != null;
                scope = scope.getEnclosingScope()) {
            for (Element element : scope.getLocalElements()) {
                if (element.getSimpleName().contentEquals(name)) {
                    return refuse(
                            RefusalCodes.CONFLICTING_DECLARATION,
                            "The name '" + name
                                    + "' is already declared in a scope that is visible from the selection.",
                            "Choose another name.");
                }
            }
        }
        return null;
    }

    /**
     * The virtual machine looks a method up in the superclasses of a class before its interfaces, and finds private
     * methods too, so a call of an interface method on a subclass in another file would find the new private method and
     * fail with IllegalAccessError, though the compiler chose the interface method.
     */
    private Outcome checkNoSubclassHasMemberNamed(String name, String kindOfMember) {
        TypeElement containingClass = captures.enclosingClass;
        if (containingClass == null) {
            return null;
        }
        TypeMirror erasedContainingClass = compilation.types.erasure(containingClass.asType());
        Outcome[] refusal = new Outcome[1];
        for (CompilationUnitTree otherUnit : compilation.unitsByFile.values()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitClass(ClassTree tree, Void unused) {
                    if (refusal[0] == null
                            && compilation.trees.getElement(getCurrentPath()) instanceof TypeElement type
                            && !type.equals(containingClass)
                            && compilation.types.isSubtype(
                                    compilation.types.erasure(type.asType()), erasedContainingClass)
                            && hasMemberNamed(type, name)) {
                        refusal[0] = refuse(
                                RefusalCodes.NAME_IN_HIERARCHY,
                                "'" + type.getSimpleName() + "', a subclass of '" + containingClass.getSimpleName()
                                        + "', declares or inherits a member named '" + name + "'; the virtual machine"
                                        + " would find the new private " + kindOfMember
                                        + " first when that member is called on the subclass.",
                                "Choose another name.");
                    }
                    return super.visitClass(tree, unused);
                }
            }.scan(new TreePath(otherUnit), null);
        }
        return refusal[0];
    }

    private boolean hasMemberNamed(TypeElement type, String name) {
        for (Element member : compilation.elements.getAllMembers(type)) {
            if (member.getSimpleName().contentEquals(name)) {
                return true;
            }
        }
        return false;
    }

    private List<Warning> warningsForStringsThatSpell(String name) {
        List<Warning> warnings = new ArrayList<>();
        for (var entry : compilation.tokensByFile.entrySet()) {
            for (Token token : entry.getValue()) {
                if (token.kind() == Token.Kind.LITERAL && token.text().equals("\"" + name + "\"")) {
                    warnings.add(new Warning(
                            RefusalCodes.NAME_IN_STRING,
                            "This string spells the new name '" + name
                                    + "'; if reflection looks a member up by it, it now finds the new one.",
                            entry.getKey(),
                            token.start(),
                            token.end()));
                }
            }
        }
        return warnings;
    }

    // ---- Writing the method ----

    /** The edits, and what the checks after them need to know. */
    private record Written(
            List<TextEdit> edits,
            Map<String, String> expectedElementByOriginalKey,
            int callStartInResult,
            int movedCodeStartInResult,
            int movedCodeLength,
            ResultCheck.Intended intended) {}

    /**
     * Writes types without their packages when the result passes every check with them, and fully qualified
     * otherwise: a short name can mean another class where the new method is declared.
     */
    private Outcome attemptWithShortOrQualifiedTypes(boolean instanceMethod, boolean naive) {
        Outcome withShortTypes = attempt(instanceMethod, naive, TypeText::withoutPackages);
        if (naive || !(withShortTypes instanceof Outcome.Refused) || isRefusedWith(withShortTypes, NEEDS_INSTANCE)) {
            return withShortTypes;
        }
        return attempt(instanceMethod, false, TypeMirror::toString);
    }

    private Outcome attempt(boolean instanceMethod, boolean naive, Function<TypeMirror, String> typeText) {
        Object written = write(instanceMethod, naive, typeText);
        if (written instanceof Outcome refusal) {
            return refusal;
        }
        Written result = (Written) written;
        if (naive) {
            return new Outcome.Success(result.edits(), List.of());
        }
        Verification verification = Verification.verify(
                compilation,
                result.edits(),
                true,
                error -> switch (String.valueOf(error.getCode())) {
                    case "compiler.err.non-static.cant.be.ref", "compiler.err.encl.class.required" -> NEEDS_INSTANCE;
                    case "compiler.err.unreported.exception.need.to.catch.or.throw" -> RefusalCodes.CHECKED_EXCEPTION;
                    case "compiler.err.cant.ref.non.effectively.final.var" -> RefusalCodes.NOT_EFFECTIVELY_FINAL;
                    default -> RefusalCodes.WOULD_INTRODUCE_ERRORS;
                },
                Verification.Mode.STRUCTURAL,
                old -> expectedAfter(old, result.expectedElementByOriginalKey()));
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        String problem = new ResultCheck(compilation, verification, file, selection, newName, resultRecordName)
                .problem(
                        result.callStartInResult(),
                        result.movedCodeStartInResult(),
                        result.movedCodeLength(),
                        result.intended());
        if (problem != null) {
            return refuse(
                    RefusalCodes.INTERNAL_VERIFICATION_FAILED,
                    "The tool's check of its own result failed: " + problem + " This is a bug in the tool.");
        }
        List<Warning> warnings = new ArrayList<>(warningsForStringsThatSpell(newName));
        if (result.intended().hasResultRecord()) {
            warnings.addAll(warningsForStringsThatSpell(resultRecordName));
        }
        return new Outcome.Success(result.edits(), warnings);
    }

    /** What a tree in the selection is expected to bind to: outer locals become parameters, and type variables the new method's own. */
    private String expectedAfter(Bindings.Binding old, Map<String, String> expectedElementByOriginalKey) {
        boolean inSelection =
                old.file().equals(file) && selection.start() <= old.start() && old.end() <= selection.end();
        if (!inSelection) {
            return old.binding();
        }
        String binding = old.binding();
        for (var entry : expectedElementByOriginalKey.entrySet()) {
            binding = Verification.replaceElement(binding, entry.getKey(), entry.getValue());
        }
        return binding;
    }

    /** A {@link Written}, or the {@link Outcome} that refuses. */
    private Object write(boolean instanceMethod, boolean naive, Function<TypeMirror, String> typeText) {
        List<VariableElement> inputs = new ArrayList<>(captures.outerLocals.keySet());
        TailReturn tailReturn = naive ? null : TailReturn.of(compilation, selection);
        // Nothing runs after a tail that returns, so no local it writes has to come back.
        List<VariableElement> writtenLocals = tailReturn == null ? new ArrayList<>(captures.written) : List.of();
        Bindings originalKeys = Bindings.of(compilation, Map.of());
        Map<String, String> expectedElementByOriginalKey = new LinkedHashMap<>();
        List<TypeMirror> signatureTypes = new ArrayList<>();
        Set<String> parameterNames = new HashSet<>();
        for (VariableElement local : inputs) {
            TypeMirror type = local.asType();
            if (!naive && !isWritableInAMemberSignature(type)) {
                return refuse(
                        RefusalCodes.TYPE_NOT_NAMEABLE,
                        "The type of '" + local.getSimpleName() + "' (" + type
                                + ") can't be written as a parameter type of a method of the class.");
            }
            if (!parameterNames.add(local.getSimpleName().toString())) {
                return refuse(
                        RefusalCodes.CONFLICTING_DECLARATION,
                        "The selection uses two locals named '" + local.getSimpleName() + "'.");
            }
            signatureTypes.add(type);
            expectedElementByOriginalKey.put(
                    originalKeys.elementKey(local), "inserted PARAMETER " + local.getSimpleName());
        }

        TypeMirror returnType;
        if (selection.isExpression()) {
            returnType = compilation.trees.getTypeMirror(selection.expression());
            if (!naive && returnType.getKind() != TypeKind.VOID && !isWritableInAMemberSignature(returnType)) {
                return refuse(
                        RefusalCodes.TYPE_NOT_NAMEABLE,
                        "The expression's type (" + returnType
                                + ") can't be written as the return type of a method of the class.");
            }
        } else if (tailReturn != null) {
            returnType = tailReturn.returnType();
            if (tailReturn.returnsAValue() && !isWritableInAMemberSignature(returnType)) {
                return refuse(
                        RefusalCodes.TYPE_NOT_NAMEABLE,
                        "The enclosing function's return type (" + returnType
                                + ") can't be written as the return type of a method of the class.");
            }
        } else if (writtenLocals.isEmpty()) {
            returnType = compilation.types.getNoType(TypeKind.VOID);
        } else if (writtenLocals.size() == 1) {
            returnType = writtenLocals.getFirst().asType();
        } else {
            returnType = null;
        }
        if (returnType != null && returnType.getKind() != TypeKind.VOID) {
            signatureTypes.add(returnType);
        }
        List<TypeMirror> writtenTypes =
                writtenLocals.stream().map(VariableElement::asType).toList();
        signatureTypes.addAll(writtenTypes);

        List<TypeMirror> exceptions = captures.thrownCheckedExceptions();
        if (exceptions == null) {
            if (!naive) {
                return refuse(
                        RefusalCodes.CHECKED_EXCEPTION,
                        "The checked exceptions the selection can throw can't be determined (a generic throws clause, or a resource without a close method).");
            }
            exceptions = List.of();
        }
        signatureTypes.addAll(exceptions);

        List<TypeMirror> mentioningTypes = new ArrayList<>(signatureTypes);
        mentioningTypes.addAll(typeVariablesSpelledInTheSelection());
        if (!naive && mentionsTwoTypeVariablesOfOneName(mentioningTypes)) {
            return refuse(
                    RefusalCodes.TYPE_NOT_NAMEABLE,
                    "The selection uses two type variables of the same name, one hiding the other, so its types can't be written in one signature.");
        }
        List<TypeVariable> ownTypeVariables = new ArrayList<>();
        for (TypeVariable variable : TypeVariables.mentionedIn(mentioningTypes)) {
            boolean isOfAMethod = variable.asElement().getEnclosingElement() instanceof ExecutableElement;
            if (isOfAMethod || !instanceMethod) {
                ownTypeVariables.add(variable);
                expectedElementByOriginalKey.put(
                        originalKeys.elementKey(variable.asElement()), "inserted TYPE_PARAMETER " + variable);
            }
        }
        if (!naive) {
            List<TypeMirror> writtenInTheSignature = new ArrayList<>(signatureTypes);
            ownTypeVariables.forEach(v -> writtenInTheSignature.add(v.getUpperBound()));
            for (TypeMirror type : writtenInTheSignature) {
                if (hasTypeAnnotation(type)) {
                    return refuse(
                            RefusalCodes.UNKNOWN_ANNOTATION,
                            "The type " + type
                                    + " has a type annotation, which the new method's signature would repeat; the tool does not know what an annotation processor would do with it there, such as add a null check.");
                }
            }
        }
        String typeParameters = TypeVariables.declarationOf(ownTypeVariables, typeText);
        String typeArguments = ownTypeVariables.isEmpty()
                ? ""
                : ownTypeVariables.stream().map(TypeMirror::toString).collect(Collectors.joining(", ", "<", ">"));

        String resultRecord = null;
        String returnTypeText;
        String resultRecordType = null;
        if (returnType != null) {
            returnTypeText = typeText.apply(returnType);
        } else {
            if (!naive) {
                Outcome refusal = checkName(resultRecordName, "record");
                if (refusal != null) {
                    return refusal;
                }
            }
            List<TypeVariable> recordTypeVariables = TypeVariables.mentionedIn(writtenTypes);
            resultRecordType = resultRecordName
                    + (recordTypeVariables.isEmpty()
                            ? ""
                            : recordTypeVariables.stream()
                                    .map(TypeMirror::toString)
                                    .collect(Collectors.joining(", ", "<", ">")));
            returnTypeText = resultRecordType;
            resultRecord = "private record " + resultRecordName
                    + TypeVariables.declarationOf(recordTypeVariables, typeText) + "("
                    + writtenLocals.stream()
                            .map(v -> typeText.apply(v.asType()) + " " + v.getSimpleName())
                            .collect(Collectors.joining(", "))
                    + ") {}";
        }

        MethodTree method = (MethodTree) enclosingMethod.getLeaf();
        String memberIndentation = indentationOfLineAt((int) compilation.start(unit, method));
        String bodyIndentation = memberIndentation + indentationStep(method, memberIndentation);
        String selectionIndentation = indentationOfLineAt(selection.start());

        StringBuilder header = new StringBuilder(memberIndentation);
        List<String> suppressedWarnings = warningsSuppressedAtTheSelection();
        if (!suppressedWarnings.isEmpty()) {
            header.append("@SuppressWarnings(")
                    .append(suppressedWarnings.size() == 1 ? "" : "{")
                    .append(suppressedWarnings.stream()
                            .map(w -> '"' + w.replace("\\", "\\\\").replace("\"", "\\\"") + '"')
                            .collect(Collectors.joining(", ")))
                    .append(suppressedWarnings.size() == 1 ? "" : "}")
                    .append(')')
                    .append(lineBreak)
                    .append(memberIndentation);
        }
        header.append("private ");
        if (!instanceMethod) {
            header.append("static ");
        }
        if (!typeParameters.isEmpty()) {
            header.append(typeParameters).append(' ');
        }
        header.append(returnTypeText).append(' ').append(newName).append('(');
        header.append(inputs.stream()
                .map(v -> typeText.apply(v.asType()) + " " + v.getSimpleName())
                .collect(Collectors.joining(", ")));
        header.append(')');
        if (!exceptions.isEmpty()) {
            header.append(" throws ").append(exceptions.stream().map(typeText).collect(Collectors.joining(", ")));
        }
        header.append(" {");

        boolean returnsTheExpression = selection.isExpression() && returnType.getKind() != TypeKind.VOID;
        String prefix =
                lineBreak + lineBreak + header + lineBreak + bodyIndentation + (returnsTheExpression ? "return " : "");
        StringBuilder suffix = new StringBuilder();
        if (selection.isExpression()) {
            suffix.append(';');
        } else if (writtenLocals.size() == 1) {
            suffix.append(lineBreak)
                    .append(bodyIndentation)
                    .append("return ")
                    .append(writtenLocals.getFirst().getSimpleName())
                    .append(';');
        } else if (writtenLocals.size() > 1) {
            suffix.append(lineBreak)
                    .append(bodyIndentation)
                    .append("return new ")
                    .append(resultRecordType)
                    .append('(')
                    .append(writtenLocals.stream()
                            .map(v -> v.getSimpleName().toString())
                            .collect(Collectors.joining(", ")))
                    .append(");");
        }
        suffix.append(lineBreak).append(memberIndentation).append('}');
        if (resultRecord != null) {
            suffix.append(lineBreak).append(lineBreak).append(memberIndentation).append(resultRecord);
        }

        String className = captures.enclosingClass == null
                ? ""
                : captures.enclosingClass.getSimpleName().toString();
        String call = (typeArguments.isEmpty() ? "" : (instanceMethod ? "this" : className) + "." + typeArguments)
                + newName + "("
                + inputs.stream().map(v -> v.getSimpleName().toString()).collect(Collectors.joining(", ")) + ")";
        StringBuilder replacement = new StringBuilder();
        int callOffsetInReplacement;
        if (selection.isExpression()) {
            callOffsetInReplacement = 0;
            replacement.append(call);
        } else if (writtenLocals.isEmpty()) {
            if (tailReturn != null && tailReturn.returnsAValue()) {
                replacement.append("return ");
            }
            callOffsetInReplacement = replacement.length();
            replacement.append(call).append(';');
        } else if (writtenLocals.size() == 1) {
            replacement.append(writtenLocals.getFirst().getSimpleName()).append(" = ");
            callOffsetInReplacement = replacement.length();
            replacement.append(call).append(';');
        } else {
            String resultVariable =
                    freshVariableName(resultRecordName.substring(0, 1).toLowerCase() + resultRecordName.substring(1));
            replacement.append("var ").append(resultVariable).append(" = ");
            callOffsetInReplacement = replacement.length();
            replacement.append(call).append(';');
            for (VariableElement variable : writtenLocals) {
                replacement
                        .append(lineBreak)
                        .append(selectionIndentation)
                        .append(variable.getSimpleName())
                        .append(" = ")
                        .append(resultVariable)
                        .append('.')
                        .append(variable.getSimpleName())
                        .append("();");
            }
        }

        int insertAt = positionAfterTheMember((int) compilation.end(unit, method));
        TextEdit declaration = TextEdit.copy(
                compilation.sources,
                file,
                insertAt,
                insertAt,
                file,
                selection.start(),
                selection.end(),
                prefix,
                suffix.toString(),
                reindentation(selectionIndentation, bodyIndentation));
        List<TextEdit> edits =
                List.of(new TextEdit(file, selection.start(), selection.end(), replacement.toString()), declaration);
        int shiftOfTheReplacement = replacement.length() - (selection.end() - selection.start());
        return new Written(
                edits,
                expectedElementByOriginalKey,
                selection.start() + callOffsetInReplacement,
                insertAt + shiftOfTheReplacement + prefix.length(),
                declaration.coreLength(),
                new ResultCheck.Intended(
                        inputs, returnType, exceptions, ownTypeVariables, resultRecord == null ? null : writtenLocals));
    }

    private String freshVariableName(String base) {
        Set<String> used = new HashSet<>();
        for (Token token : compilation.tokensByFile.get(file)) {
            if (token.kind() == Token.Kind.IDENTIFIER) {
                used.add(token.text());
            }
        }
        used.add(newName);
        used.add(resultRecordName);
        String name = base;
        for (int i = 2; used.contains(name); i++) {
            name = base + i;
        }
        return name;
    }

    private List<TypeMirror> typeVariablesSpelledInTheSelection() {
        List<TypeMirror> variables = new ArrayList<>();
        for (TreePath root : selection.roots()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitIdentifier(IdentifierTree tree, Void unused) {
                    Element element = compilation.trees.getElement(getCurrentPath());
                    if (element != null && element.getKind() == ElementKind.TYPE_PARAMETER) {
                        variables.add(element.asType());
                    }
                    return super.visitIdentifier(tree, unused);
                }
            }.scan(root, null);
        }
        return variables;
    }

    private static boolean mentionsTwoTypeVariablesOfOneName(List<TypeMirror> types) {
        Map<String, Element> byName = new LinkedHashMap<>();
        boolean[] clash = new boolean[1];
        Set<Element> visited = new HashSet<>();
        for (TypeMirror type : types) {
            collectTypeVariableElements(type, byName, visited, clash);
        }
        return clash[0];
    }

    private static void collectTypeVariableElements(
            TypeMirror type, Map<String, Element> byName, Set<Element> visited, boolean[] clash) {
        switch (type) {
            case null -> {}
            case TypeVariable variable -> {
                Element element = variable.asElement();
                Element other = byName.putIfAbsent(element.getSimpleName().toString(), element);
                if (other != null && !other.equals(element)) {
                    clash[0] = true;
                }
                if (visited.add(element)) {
                    collectTypeVariableElements(variable.getUpperBound(), byName, visited, clash);
                }
            }
            case IntersectionType intersection ->
                intersection.getBounds().forEach(b -> collectTypeVariableElements(b, byName, visited, clash));
            case ArrayType array -> collectTypeVariableElements(array.getComponentType(), byName, visited, clash);
            case DeclaredType declared -> {
                declared.getTypeArguments().forEach(a -> collectTypeVariableElements(a, byName, visited, clash));
                if (declared.getEnclosingType().getKind() != TypeKind.NONE) {
                    collectTypeVariableElements(declared.getEnclosingType(), byName, visited, clash);
                }
            }
            case WildcardType wildcard -> {
                collectTypeVariableElements(wildcard.getExtendsBound(), byName, visited, clash);
                collectTypeVariableElements(wildcard.getSuperBound(), byName, visited, clash);
            }
            default -> {}
        }
    }

    /**
     * The warnings that the enclosing method, or a declaration of a local that contains the selection, suppresses: the
     * new method suppresses them too, so a build that treats warnings as errors still compiles. A {@code @Deprecated}
     * method suppresses the warnings for the deprecated code it uses.
     */
    private List<String> warningsSuppressedAtTheSelection() {
        Set<String> warnings = new LinkedHashSet<>();
        for (TreePath path = selection.roots().getFirst().getParentPath();
                path != null && path != enclosingMethod.getParentPath();
                path = path.getParentPath()) {
            if (!(path.getLeaf() instanceof MethodTree || path.getLeaf() instanceof VariableTree)) {
                continue;
            }
            Element declaration = compilation.trees.getElement(path);
            if (declaration == null) {
                continue;
            }
            for (AnnotationMirror annotation : declaration.getAnnotationMirrors()) {
                String type = ((TypeElement) annotation.getAnnotationType().asElement())
                        .getQualifiedName()
                        .toString();
                if ("java.lang.Deprecated".equals(type)) {
                    warnings.add("deprecation");
                }
                if (!"java.lang.SuppressWarnings".equals(type)) {
                    continue;
                }
                for (var value : annotation.getElementValues().values()) {
                    if (value.getValue() instanceof List<?> values) {
                        for (Object warning : values) {
                            if (warning instanceof AnnotationValue annotationValue
                                    && annotationValue.getValue() instanceof String text) {
                                warnings.add(text);
                            }
                        }
                    }
                }
            }
        }
        return new ArrayList<>(warnings);
    }

    /** Whether the type, or a type it is made of, is annotated, such as {@code List<@Nullable String>}. */
    private static boolean hasTypeAnnotation(TypeMirror type) {
        if (type == null) {
            return false;
        }
        if (!type.getAnnotationMirrors().isEmpty()) {
            return true;
        }
        return switch (type) {
            case ArrayType array -> hasTypeAnnotation(array.getComponentType());
            case DeclaredType declared ->
                declared.getTypeArguments().stream().anyMatch(ExtractMethod::hasTypeAnnotation)
                        || hasTypeAnnotation(declared.getEnclosingType());
            case WildcardType wildcard ->
                hasTypeAnnotation(wildcard.getExtendsBound()) || hasTypeAnnotation(wildcard.getSuperBound());
            case IntersectionType intersection ->
                intersection.getBounds().stream().anyMatch(ExtractMethod::hasTypeAnnotation);
            default -> false;
        };
    }

    /** Whether a type can be written where members are declared: nameable, and not a class declared in a method. */
    private static boolean isWritableInAMemberSignature(TypeMirror type) {
        return SelectionPreconditions.isNameable(type) && !mentionsLocalType(type);
    }

    private static boolean mentionsLocalType(TypeMirror type) {
        return switch (type) {
            case null -> false;
            case ArrayType array -> mentionsLocalType(array.getComponentType());
            case DeclaredType declared ->
                isDeclaredInAMethod(declared.asElement())
                        || declared.getTypeArguments().stream().anyMatch(ExtractMethod::mentionsLocalType)
                        || mentionsLocalType(declared.getEnclosingType());
            case WildcardType wildcard ->
                mentionsLocalType(wildcard.getExtendsBound()) || mentionsLocalType(wildcard.getSuperBound());
            default -> false;
        };
    }

    private static boolean isDeclaredInAMethod(Element type) {
        for (Element element = type; element != null; element = element.getEnclosingElement()) {
            if (element instanceof TypeElement typeElement
                    && typeElement.getNestingKind() != NestingKind.TOP_LEVEL
                    && typeElement.getNestingKind() != NestingKind.MEMBER) {
                return true;
            }
        }
        return false;
    }

    // ---- Layout ----

    /** The whitespace that starts the line the position is on. */
    private String indentationOfLineAt(int position) {
        int lineStart = text.lastIndexOf('\n', position - 1) + 1;
        int end = lineStart;
        while (end < text.length() && (text.charAt(end) == ' ' || text.charAt(end) == '\t')) {
            end++;
        }
        return text.substring(lineStart, end);
    }

    /** One level of indentation, as the enclosing method's first statement shows it. */
    private String indentationStep(MethodTree method, String memberIndentation) {
        if (method.getBody() != null && !method.getBody().getStatements().isEmpty()) {
            int statementStart = (int)
                    compilation.start(unit, method.getBody().getStatements().getFirst());
            String statementIndentation = indentationOfLineAt(statementStart);
            boolean startsItsLine = text.substring(text.lastIndexOf('\n', statementStart - 1) + 1, statementStart)
                    .isBlank();
            if (startsItsLine
                    && statementIndentation.startsWith(memberIndentation)
                    && statementIndentation.length() > memberIndentation.length()) {
                return statementIndentation.substring(memberIndentation.length());
            }
        }
        return memberIndentation.contains("\t") ? "\t" : "    ";
    }

    /** After the member, and after a comment that ends its last line, so the comment stays with the member. */
    private int positionAfterTheMember(int memberEnd) {
        int lineEnd = text.indexOf('\n', memberEnd);
        if (lineEnd < 0) {
            lineEnd = text.length();
        }
        if (lineEnd > memberEnd && text.charAt(lineEnd - 1) == '\r') {
            lineEnd--;
        }
        String restOfLine = text.substring(memberEnd, lineEnd).strip();
        return restOfLine.isEmpty() || restOfLine.startsWith("//") ? lineEnd : memberEnd;
    }

    /** Edits that give each further line of the selection the indentation of the new method's body. */
    private List<TextEdit> reindentation(String from, String to) {
        List<TextEdit> edits = new ArrayList<>();
        if (from.equals(to)) {
            return edits;
        }
        for (int lineStart = text.indexOf('\n', selection.start()) + 1;
                lineStart > 0 && lineStart < selection.end();
                lineStart = text.indexOf('\n', lineStart) + 1) {
            int start = lineStart;
            boolean isInsideALiteral = compilation.tokensByFile.get(file).stream()
                    .anyMatch(t -> t.kind() == Token.Kind.LITERAL && t.start() < start && start < t.end());
            if (!isInsideALiteral
                    && text.startsWith(from, lineStart)
                    && lineStart + from.length() < selection.end()
                    && !isLineBreak(text.charAt(lineStart + from.length()))) {
                edits.add(new TextEdit(file, lineStart, lineStart + from.length(), to));
            }
        }
        return edits;
    }

    private static boolean isLineBreak(char c) {
        return c == '\n' || c == '\r';
    }
}
