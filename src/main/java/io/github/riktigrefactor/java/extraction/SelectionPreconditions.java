package io.github.riktigrefactor.java.extraction;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BreakTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ContinueTree;
import com.sun.source.tree.DoWhileLoopTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LabeledStatementTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.PrimitiveType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/**
 * The preconditions for moving a selection into a function that is called where the selection was, whatever form the
 * function takes.
 */
public final class SelectionPreconditions {
    /** How refusal messages name the function the selection moves into, such as "a lambda" and "the lambda". */
    public record FunctionWording(String aFunction, String theFunction) {}

    private final Compilation compilation;
    private final String file;
    private final Selection selection;
    private final FunctionWording wording;

    public SelectionPreconditions(Compilation compilation, String file, Selection selection, FunctionWording wording) {
        this.compilation = compilation;
        this.file = file;
        this.selection = selection;
        this.wording = wording;
    }

    /** The refusal for the first precondition that does not hold, or null when all hold. */
    public Outcome refusal(Captures captures) {
        TailReturn tailReturn = TailReturn.of(compilation, selection);
        Outcome refusal = selection.isExpression() ? checkExpression() : null;
        if (refusal == null) {
            refusal = checkControlFlow(tailReturn != null);
        }
        if (refusal == null) {
            refusal = checkDeclarationsEscape();
        }
        if (refusal != null) {
            return refusal;
        }
        if (tailReturn != null && tailReturn.returnType() == null) {
            return refuse(
                    RefusalCodes.TYPE_NOT_NAMEABLE,
                    "What the enclosing lambda returns can't be written as the return type of " + wording.theFunction()
                            + ".");
        }
        if (captures.refusalCode != null) {
            return refuse(captures.refusalCode, captures.refusalMessage);
        }
        for (var local : captures.outerLocals.keySet()) {
            if (local.getConstantValue() != null) {
                return refuse(
                        RefusalCodes.CONSTANT_EXPRESSION,
                        "The local '" + local.getSimpleName()
                                + "' is a compile-time constant; as a parameter it would not be, which can change conversions and the identity of strings.",
                        "Include the declaration of '" + local.getSimpleName() + "' in the selection.");
            }
        }
        if (selection.isExpression() && !captures.written.isEmpty()) {
            return refuse(
                    RefusalCodes.WRITES_OUTER_VARIABLE,
                    "The selected expression assigns a local declared outside it; only whole statements can return a written variable.",
                    "Select the whole statement instead.");
        }
        if (!captures.written.isEmpty() && captures.isInsideTry()) {
            return refuse(
                    RefusalCodes.WRITES_LOST_ON_EXCEPTION,
                    "Inside a try statement, the selection assigns a local declared outside it; an exception would lose the assignment, because "
                            + wording.theFunction() + " returns values only when it completes.");
        }
        return null;
    }

    private Outcome refuse(String code, String message) {
        return Outcome.refuse(code, message, file, selection.start(), selection.end());
    }

    private Outcome refuse(String code, String message, String suggestion) {
        return Outcome.refuse(code, message, file, selection.start(), selection.end(), suggestion);
    }

    private Outcome checkExpression() {
        TreePath path = selection.expression();
        Tree tree = path.getLeaf();
        Tree parent = path.getParentPath().getLeaf();
        Element element = compilation.trees.getElement(path);
        boolean isTypeOrPackage = element instanceof TypeElement || element instanceof PackageElement;
        boolean isMethodName =
                parent instanceof MethodInvocationTree invocation && invocation.getMethodSelect() == tree;
        boolean isSuper = tree instanceof IdentifierTree identifier
                && identifier.getName().contentEquals("super");
        if (isTypeOrPackage || isMethodName || isSuper) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The selection is not an expression that denotes a value.");
        }
        boolean isWriteTarget = switch (parent) {
            case AssignmentTree assignment -> assignment.getVariable() == tree;
            case CompoundAssignmentTree assignment -> assignment.getVariable() == tree;
            case UnaryTree unary -> unary.getExpression() == tree && isIncrementOrDecrement(unary.getKind());
            default -> false;
        };
        if (isWriteTarget) {
            return refuse(
                    RefusalCodes.SELECTION_IS_VARIABLE,
                    "The expression is assigned to, so it denotes a variable; " + wording.aFunction()
                            + " would return only its value.");
        }
        boolean isTargetTyped = tree.getKind() == Tree.Kind.LAMBDA_EXPRESSION
                || tree.getKind() == Tree.Kind.MEMBER_REFERENCE
                || tree.getKind() == Tree.Kind.NULL_LITERAL
                || (tree instanceof NewArrayTree array && array.getType() == null);
        if (isTargetTyped) {
            return refuse(
                    RefusalCodes.TARGET_TYPED_EXPRESSION,
                    "The expression's meaning depends on its target type (a lambda, method reference, null, or array initializer).");
        }
        if (isConstantExpression(path)) {
            return refuse(
                    RefusalCodes.CONSTANT_EXPRESSION,
                    "The expression is a compile-time constant; the call would not be, which can change types, conversions and switch labels.");
        }
        TypeMirror type = compilation.trees.getTypeMirror(path);
        if (type == null) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The selection is not an expression that denotes a value.");
        }
        if (type.getKind() == TypeKind.VOID && !(parent instanceof ExpressionStatementTree)) {
            return refuse(RefusalCodes.INVALID_SELECTION, "The expression has no value.");
        }
        if (type.getKind() != TypeKind.VOID && !isNameable(type)) {
            return refuse(
                    RefusalCodes.TYPE_NOT_NAMEABLE,
                    "The expression's type (" + type
                            + ") can't be written as a type argument, such as an anonymous class or intersection type.");
        }
        if (returningItWouldAddACast(path, type)) {
            return refuse(
                    RefusalCodes.TARGET_TYPED_EXPRESSION,
                    "The expression reads a generic member whose erased type is wider than the expression's type ("
                            + type + "); returning it would add a cast that the code around it might not make, which"
                            + " throws when the value is not of that type (heap pollution).");
        }
        return null;
    }

    /**
     * Whether the expression's value would be cast when returned with the expression's type: it is a call or field of a
     * generic member, whose erased type the compiler casts only as far as the code around it needs.
     */
    private boolean returningItWouldAddACast(TreePath path, TypeMirror type) {
        while (path.getLeaf() instanceof ParenthesizedTree parenthesized) {
            path = new TreePath(path, parenthesized.getExpression());
        }
        Element element = compilation.trees.getElement(path);
        TypeMirror declared;
        if (path.getLeaf() instanceof MethodInvocationTree && element instanceof ExecutableElement method) {
            declared = method.getReturnType();
        } else if (element != null && element.getKind() == ElementKind.FIELD) {
            declared = element.asType();
        } else {
            return false;
        }
        return type.getKind() != TypeKind.VOID
                && !compilation.types.isSubtype(compilation.types.erasure(declared), compilation.types.erasure(type));
    }

    private static boolean isIncrementOrDecrement(Tree.Kind kind) {
        return kind == Tree.Kind.PREFIX_INCREMENT
                || kind == Tree.Kind.PREFIX_DECREMENT
                || kind == Tree.Kind.POSTFIX_INCREMENT
                || kind == Tree.Kind.POSTFIX_DECREMENT;
    }

    /** Conservatively: whether the expression may be a constant expression (Java §15.29). */
    private boolean isConstantExpression(TreePath path) {
        return switch (path.getLeaf()) {
            case LiteralTree literal -> literal.getKind() != Tree.Kind.NULL_LITERAL;
            case ParenthesizedTree parenthesized ->
                isConstantExpression(new TreePath(path, parenthesized.getExpression()));
            case TypeCastTree cast -> isConstantExpression(new TreePath(path, cast.getExpression()));
            case UnaryTree unary ->
                !isIncrementOrDecrement(unary.getKind())
                        && isConstantExpression(new TreePath(path, unary.getExpression()));
            case BinaryTree binary ->
                isConstantExpression(new TreePath(path, binary.getLeftOperand()))
                        && isConstantExpression(new TreePath(path, binary.getRightOperand()));
            case ConditionalExpressionTree conditional ->
                isConstantExpression(new TreePath(path, conditional.getCondition()))
                        && isConstantExpression(new TreePath(path, conditional.getTrueExpression()))
                        && isConstantExpression(new TreePath(path, conditional.getFalseExpression()));
            case IdentifierTree identifier -> isConstantVariable(path);
            case MemberSelectTree select -> isConstantVariable(path);
            default -> false;
        };
    }

    private boolean isConstantVariable(TreePath path) {
        return compilation.trees.getElement(path) instanceof VariableElement variable
                && variable.getConstantValue() != null;
    }

    public static boolean isNameable(TypeMirror type) {
        return switch (type) {
            case PrimitiveType primitive -> true;
            case ArrayType array -> isNameable(array.getComponentType());
            case DeclaredType declared ->
                ((TypeElement) declared.asElement()).getNestingKind() != NestingKind.ANONYMOUS
                        && declared.getTypeArguments().stream().allMatch(SelectionPreconditions::isNameable)
                        && (declared.getEnclosingType().getKind() == TypeKind.NONE
                                || isNameable(declared.getEnclosingType()));
            case TypeVariable variable -> !variable.toString().contains("capture#");
            case WildcardType wildcard ->
                (wildcard.getExtendsBound() == null || isNameable(wildcard.getExtendsBound()))
                        && (wildcard.getSuperBound() == null || isNameable(wildcard.getSuperBound()));
            default -> false;
        };
    }

    /**
     * Refuses break, continue or yield whose target is outside the selection, and return unless the selection ends the
     * function's body.
     */
    private Outcome checkControlFlow(boolean endsTheFunction) {
        for (TreePath root : selection.roots()) {
            if (root.getLeaf() instanceof ClassTree) {
                // A local class declaration: jumps in its methods stay in them.
                continue;
            }
            Outcome[] refusal = new Outcome[1];
            new TreePathScanner<Void, Void>() {
                private final Deque<Tree> jumpTargets = new ArrayDeque<>();
                private final Set<String> labels = new HashSet<>();

                @Override
                public Void scan(TreePath path, Void unused) {
                    enter(path.getLeaf());
                    try {
                        return super.scan(path, unused);
                    } finally {
                        exit(path.getLeaf());
                    }
                }

                @Override
                public Void scan(Tree tree, Void unused) {
                    if (tree == null || refusal[0] != null) {
                        return null;
                    }
                    if (tree instanceof LambdaExpressionTree || tree instanceof ClassTree) {
                        return null;
                    }
                    enter(tree);
                    try {
                        return super.scan(tree, unused);
                    } finally {
                        exit(tree);
                    }
                }

                private static boolean isJumpTarget(Tree tree) {
                    return tree instanceof ForLoopTree
                            || tree instanceof EnhancedForLoopTree
                            || tree instanceof WhileLoopTree
                            || tree instanceof DoWhileLoopTree
                            || tree instanceof SwitchTree
                            || tree instanceof SwitchExpressionTree;
                }

                private void enter(Tree tree) {
                    if (isJumpTarget(tree)) {
                        jumpTargets.push(tree);
                    }
                    if (tree instanceof LabeledStatementTree labeled) {
                        labels.add(labeled.getLabel().toString());
                    }
                }

                private void exit(Tree tree) {
                    if (isJumpTarget(tree)) {
                        jumpTargets.pop();
                    }
                    if (tree instanceof LabeledStatementTree labeled) {
                        labels.remove(labeled.getLabel().toString());
                    }
                }

                @Override
                public Void visitReturn(ReturnTree tree, Void unused) {
                    if (endsTheFunction) {
                        return super.visitReturn(tree, unused);
                    }
                    refusal[0] = refuse(
                            RefusalCodes.NON_LOCAL_CONTROL_FLOW,
                            "The selection contains `return`, which would return from " + wording.theFunction()
                                    + " instead of the enclosing function, and the selection does not end that function's body.",
                            "Extend the selection to the last statement of the function, or exclude the return statement.");
                    return null;
                }

                @Override
                public Void visitBreak(BreakTree tree, Void unused) {
                    boolean hasTarget = tree.getLabel() == null
                            ? jumpTargets.stream().anyMatch(t -> !(t instanceof SwitchExpressionTree))
                            : labels.contains(tree.getLabel().toString());
                    if (!hasTarget) {
                        refusal[0] = refuse(
                                RefusalCodes.NON_LOCAL_CONTROL_FLOW,
                                "The selection contains `break` whose target is outside the selection.",
                                "Include the enclosing loop or switch in the selection.");
                    }
                    return null;
                }

                @Override
                public Void visitContinue(ContinueTree tree, Void unused) {
                    boolean hasTarget = tree.getLabel() == null
                            ? jumpTargets.stream()
                                    .anyMatch(t -> !(t instanceof SwitchTree) && !(t instanceof SwitchExpressionTree))
                            : labels.contains(tree.getLabel().toString());
                    if (!hasTarget) {
                        refusal[0] = refuse(
                                RefusalCodes.NON_LOCAL_CONTROL_FLOW,
                                "The selection contains `continue` whose loop is outside the selection.",
                                "Include the enclosing loop in the selection.");
                    }
                    return super.visitContinue(tree, unused);
                }

                @Override
                public Void visitYield(YieldTree tree, Void unused) {
                    if (jumpTargets.stream().noneMatch(t -> t instanceof SwitchExpressionTree)) {
                        refusal[0] = refuse(
                                RefusalCodes.NON_LOCAL_CONTROL_FLOW,
                                "The selection contains `yield` whose switch expression is outside the selection.",
                                "Include the enclosing switch expression in the selection.");
                        return null;
                    }
                    return super.visitYield(tree, unused);
                }
            }.scan(root, null);
            if (refusal[0] != null) {
                return refusal[0];
            }
        }
        return null;
    }

    /** A local or class the selection declares would no longer be in scope after it. */
    private Outcome checkDeclarationsEscape() {
        Set<Element> declaredInside = new HashSet<>();
        for (TreePath root : selection.roots()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitVariable(VariableTree tree, Void unused) {
                    declaredInside.add(compilation.trees.getElement(getCurrentPath()));
                    return super.visitVariable(tree, unused);
                }

                @Override
                public Void visitClass(ClassTree tree, Void unused) {
                    declaredInside.add(compilation.trees.getElement(getCurrentPath()));
                    return super.visitClass(tree, unused);
                }
            }.scan(root, null);
        }
        if (declaredInside.isEmpty()) {
            return null;
        }
        var unit = compilation.unitsByFile.get(file);
        Outcome[] refusal = new Outcome[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(IdentifierTree tree, Void unused) {
                long position = compilation.start(unit, tree);
                if (refusal[0] == null
                        && !selection.contains(position)
                        && declaredInside.contains(compilation.trees.getElement(getCurrentPath()))) {
                    refusal[0] = refuse(
                            RefusalCodes.DECLARATION_ESCAPES,
                            "'" + tree.getName()
                                    + "' is declared in the selection and used after it, where it would no longer be in scope.",
                            "Extend the selection to include every use, or move the declaration out of the selection.");
                }
                return null;
            }
        }.scan(new TreePath(unit), null);
        return refusal[0];
    }
}
