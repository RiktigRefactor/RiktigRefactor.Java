package io.github.riktigrefactor.java.unrollloop;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.BreakTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ContinueTree;
import com.sun.source.tree.DoWhileLoopTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LabeledStatementTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.Bindings;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.CopiedCode;
import io.github.riktigrefactor.java.analysis.Expressions;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Support;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.Element;
import javax.lang.model.element.Modifier;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeMirror;

/**
 * Replaces a counting {@code for} loop over int literals, or an enhanced {@code for} over an array creation of
 * literals, by one block per iteration that declares a fresh loop variable and runs the body unchanged. The cursor is on
 * the loop.
 */
public final class UnrollLoop {
    static final int MAXIMUM_ITERATIONS = 10;

    private UnrollLoop() {}

    public static Outcome run(Map<String, String> sources, String file, int cursor) {
        return run(sources, file, cursor, false);
    }

    /** The deliberately naive Unroll Loop: copies the body without a block, so declarations are repeated. */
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
        String text = sources.get(file);
        TreePath[] found = new TreePath[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree instanceof ForLoopTree
                        || tree instanceof EnhancedForLoopTree
                        || tree instanceof WhileLoopTree
                        || tree instanceof DoWhileLoopTree) {
                    if (compilation.start(unit, tree) <= cursor && cursor <= compilation.end(unit, tree)) {
                        found[0] = new TreePath(getCurrentPath(), tree);
                    }
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null);
        if (found[0] == null) {
            return Outcome.refuse(RefusalCodes.NOT_A_LOOP, "The cursor is not on a loop.", file, cursor, cursor);
        }
        TreePath loop = found[0];
        int start = (int) compilation.start(unit, loop.getLeaf());
        int end = (int) compilation.end(unit, loop.getLeaf());
        StatementTree body;
        String variableDeclaration;
        List<String> values = new ArrayList<>();
        Element variable;
        boolean counting;
        if (loop.getLeaf() instanceof ForLoopTree forLoop) {
            counting = true;
            body = forLoop.getStatement();
            String failure = countingValues(compilation, loop, forLoop, values);
            if (failure != null) {
                return refuse(RefusalCodes.UNSUPPORTED_LOOP, failure, file, start);
            }
            VariableTree declared = (VariableTree) forLoop.getInitializer().getFirst();
            variable = compilation.trees.getElement(new TreePath(loop, declared));
            variableDeclaration = text.substring(
                    (int) compilation.start(unit, declared), (int) compilation.start(unit, declared.getInitializer()));
        } else if (loop.getLeaf() instanceof EnhancedForLoopTree each) {
            counting = false;
            body = each.getStatement();
            if (!(each.getExpression() instanceof NewArrayTree array)
                    || array.getInitializers() == null
                    || array.getType() == null) {
                return refuse(
                        RefusalCodes.UNSUPPORTED_LOOP,
                        "The loop is not over an array creation with an initializer.",
                        file,
                        start);
            }
            for (var element : array.getInitializers()) {
                if (!(element instanceof LiteralTree)) {
                    return refuse(
                            RefusalCodes.UNSUPPORTED_LOOP, "An element of the array is not a literal.", file, start);
                }
                values.add(
                        text.substring((int) compilation.start(unit, element), (int) compilation.end(unit, element)));
            }
            variable = compilation.trees.getElement(new TreePath(loop, each.getVariable()));
            variableDeclaration = text.substring((int) compilation.start(unit, each.getVariable()), (int)
                            compilation.end(unit, each.getVariable()))
                    + " = ";
        } else {
            return refuse(RefusalCodes.UNSUPPORTED_LOOP, "Only for and enhanced for loops are supported.", file, start);
        }
        if (!naive && !counting) {
            Outcome refusal = checkVariableGetsTheSameValues(
                    compilation, loop, (EnhancedForLoopTree) loop.getLeaf(), variable, file, start);
            if (refusal != null) {
                return refusal;
            }
        }
        if (values.isEmpty()) {
            return refuse(RefusalCodes.UNSUPPORTED_LOOP, "The loop never runs.", file, start);
        }
        if (!naive) {
            if (values.size() > MAXIMUM_ITERATIONS) {
                return refuse(
                        RefusalCodes.LOOP_TOO_LONG,
                        "The loop runs more than " + MAXIMUM_ITERATIONS + " times.",
                        file,
                        start);
            }
            if (loop.getParentPath().getLeaf() instanceof LabeledStatementTree) {
                return refuse(RefusalCodes.LOOP_EXIT, "The loop has a label.", file, start);
            }
            String exit = exitsLoop(body);
            if (exit != null) {
                return refuse(RefusalCodes.LOOP_EXIT, exit, file, start);
            }
            if (hasCodeThatIsSeparateAtEachPlace(body)) {
                return refuse(
                        RefusalCodes.SEPARATE_AT_EACH_PLACE,
                        "The body has a lambda, a method reference or a class, which would become a different one in each copy.",
                        file,
                        start);
            }
            if (counting && assigns(compilation, new TreePath(loop, body), variable)) {
                return refuse(
                        RefusalCodes.LOOP_VARIABLE_ASSIGNED,
                        "The body assigns the loop variable, and the next value depends on it.",
                        file,
                        start);
            }
            String header = text.substring(start, (int) compilation.start(unit, body));
            if (header.contains("//") || header.contains("/*")) {
                return refuse(
                        RefusalCodes.COMMENT_WOULD_BE_LOST,
                        "A comment in the loop header would be deleted.",
                        file,
                        start);
            }
            if (!(loop.getParentPath().getLeaf() instanceof BlockTree)
                    && !(loop.getParentPath().getLeaf() instanceof com.sun.source.tree.CaseTree)) {
                return refuse(RefusalCodes.NO_STATEMENT_CONTEXT, "The loop is not directly in a block.", file, start);
            }
        }
        String indentation = Names.indentationBefore(text, start);
        if (indentation == null) {
            return refuse(RefusalCodes.NO_STATEMENT_CONTEXT, "The loop shares its line with other code.", file, start);
        }
        String inner;
        if (body instanceof BlockTree block) {
            int bodyStart = (int) compilation.start(unit, body);
            int bodyEnd = (int) compilation.end(unit, body);
            inner = text.substring(bodyStart + 1, bodyEnd - 1);
            if (!inner.startsWith("\n") && !inner.isBlank()) {
                inner = "\n" + indentation + "    " + inner.strip() + "\n" + indentation;
            }
        } else {
            inner = "\n" + indentation + "    "
                    + text.substring((int) compilation.start(unit, body), (int) compilation.end(unit, body)) + "\n"
                    + indentation;
        }
        StringBuilder copies = new StringBuilder();
        List<Integer> bodyStarts = new ArrayList<>();
        for (String value : values) {
            if (!copies.isEmpty()) {
                copies.append("\n").append(indentation);
            }
            if (naive) {
                copies.append(variableDeclaration).append(value).append(";").append(inner);
            } else {
                copies.append("{\n")
                        .append(indentation)
                        .append("    ")
                        .append(variableDeclaration)
                        .append(value)
                        .append(";");
                bodyStarts.add(start + copies.length());
                copies.append(inner).append("}");
            }
        }
        List<TextEdit> edits = List.of(new TextEdit(file, start, end, copies.toString()));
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
        int braces = body instanceof BlockTree ? 1 : 0;
        long bodyStart = compilation.start(unit, body) + braces;
        long bodyEnd = compilation.end(unit, body) - braces;
        List<String> meaning = CopiedCode.original(
                        compilation,
                        e -> e.equals(variable) || isDeclaredBetween(compilation, unit, bodyStart, bodyEnd, e))
                .meaningOf(file, bodyStart, bodyEnd);
        CopiedCode edited = CopiedCode.edited(verification);
        for (int copyStart : bodyStarts) {
            if (!edited.meaningOf(file, copyStart, copyStart + inner.length()).equals(meaning)) {
                return refuse(
                        RefusalCodes.BINDING_WOULD_CHANGE,
                        "A name in the body would refer to a different declaration, or an expression would have a different type, in a copy.",
                        file,
                        start);
            }
        }
        return new Outcome.Success(edits, List.of());
    }

    /**
     * Each copy assigns a literal to the variable directly, without the array between them: the array must not convert
     * the literal in another way, and the variable must not become a constant.
     */
    private static Outcome checkVariableGetsTheSameValues(
            Compilation compilation,
            TreePath loop,
            EnhancedForLoopTree each,
            Element variable,
            String file,
            int start) {
        if (variable.getModifiers().contains(Modifier.FINAL) && Expressions.canBeConstant(variable.asType())) {
            return refuse(
                    RefusalCodes.CONSTANT_EXPRESSION,
                    "The loop variable is final, so a copy with a literal value would be a compile-time constant, which can change conversions and the identity of strings.",
                    file,
                    start);
        }
        TreePath array = new TreePath(loop, each.getExpression());
        TypeMirror elementType = ((ArrayType) compilation.trees.getTypeMirror(array)).getComponentType();
        boolean isVar = compilation.tokensByFile.get(file).stream()
                .anyMatch(token -> "var".equals(token.text())
                        && compilation.start(loop.getCompilationUnit(), each.getVariable()) <= token.start()
                        && token.end() <= compilation.end(loop.getCompilationUnit(), each.getVariable()));
        boolean convertsLikeTheArray = !isVar && compilation.types.isSameType(variable.asType(), elementType);
        for (var element : ((NewArrayTree) each.getExpression()).getInitializers()) {
            TypeMirror literalType = compilation.trees.getTypeMirror(new TreePath(array, element));
            boolean isNull = element.getKind() == Tree.Kind.NULL_LITERAL && !isVar;
            if (!convertsLikeTheArray && !isNull && !compilation.types.isSameType(literalType, elementType)) {
                return refuse(
                        RefusalCodes.TARGET_TYPED_EXPRESSION,
                        "The array converts an element to " + elementType
                                + ", so assigning the literal directly to the loop variable could give another value.",
                        file,
                        start);
            }
        }
        return null;
    }

    /** Fills {@code values} for {@code for (int i = A; i < B; i++)} and its variants; returns why not, or null. */
    private static String countingValues(
            Compilation compilation, TreePath loop, ForLoopTree forLoop, List<String> values) {
        if (forLoop.getInitializer().size() != 1
                || !(forLoop.getInitializer().getFirst() instanceof VariableTree declared)
                || declared.getInitializer() == null) {
            return "The loop must declare exactly one counter in its header.";
        }
        if (!(declared.getInitializer() instanceof LiteralTree first)
                || !(first.getValue() instanceof Integer || first.getValue() instanceof Long)) {
            return "The counter must start at an integer literal.";
        }
        String type = declared.getType().toString();
        if (!"int".equals(type) && !"long".equals(type)) {
            return "The counter must be an int or a long.";
        }
        if (!(forLoop.getCondition() instanceof BinaryTree condition)
                || !(condition.getLeftOperand() instanceof IdentifierTree name)
                || !name.getName().equals(declared.getName())
                || !(condition.getRightOperand() instanceof LiteralTree limit)
                || !(limit.getValue() instanceof Integer || limit.getValue() instanceof Long)) {
            return "The condition must compare the counter with an integer literal.";
        }
        if (forLoop.getUpdate().size() != 1
                || !(forLoop.getUpdate().getFirst() instanceof ExpressionStatementTree update)
                || !(update.getExpression() instanceof UnaryTree step)
                || !(step.getExpression() instanceof IdentifierTree stepped)
                || !stepped.getName().equals(declared.getName())) {
            return "The update must be i++, ++i, i-- or --i.";
        }
        long from = ((Number) first.getValue()).longValue();
        long to = ((Number) limit.getValue()).longValue();
        boolean up = step.getKind() == Tree.Kind.POSTFIX_INCREMENT || step.getKind() == Tree.Kind.PREFIX_INCREMENT;
        boolean down = step.getKind() == Tree.Kind.POSTFIX_DECREMENT || step.getKind() == Tree.Kind.PREFIX_DECREMENT;
        long step1 = up ? 1 : -1;
        if (!up && !down) {
            return "The update must be i++, ++i, i-- or --i.";
        }
        boolean ok = switch (condition.getKind()) {
            case LESS_THAN -> up;
            case LESS_THAN_EQUAL -> up;
            case GREATER_THAN -> down;
            case GREATER_THAN_EQUAL -> down;
            default -> false;
        };
        if (!ok) {
            return "The condition does not match the direction of the update.";
        }
        long limitValue = switch (condition.getKind()) {
            case LESS_THAN -> to - 1;
            case LESS_THAN_EQUAL -> to;
            case GREATER_THAN -> to + 1;
            default -> to;
        };
        long lastBeforeOverflow = "int".equals(type)
                ? (up ? Integer.MAX_VALUE : Integer.MIN_VALUE)
                : (up ? Long.MAX_VALUE : Long.MIN_VALUE);
        if (up ? limitValue >= lastBeforeOverflow : limitValue <= lastBeforeOverflow) {
            return "The counter overflows before the condition is false, so the loop does not end there.";
        }
        for (long v = from; up ? v <= limitValue : v >= limitValue; v += step1) {
            values.add(Long.toString(v) + ("long".equals(type) ? "L" : ""));
            if (values.size() > 1000) {
                break;
            }
        }
        return null;
    }

    private static boolean isDeclaredBetween(
            Compilation compilation, CompilationUnitTree unit, long start, long end, Element element) {
        TreePath declaration = compilation.trees.getPath(element);
        return declaration != null
                && declaration.getCompilationUnit() == unit
                && start <= compilation.start(unit, declaration.getLeaf())
                && compilation.end(unit, declaration.getLeaf()) <= end;
    }

    private static boolean hasCodeThatIsSeparateAtEachPlace(Tree body) {
        boolean[] found = new boolean[1];
        new com.sun.source.util.TreeScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree instanceof LambdaExpressionTree
                        || tree instanceof MemberReferenceTree
                        || tree instanceof ClassTree) {
                    found[0] = true;
                }
                return super.scan(tree, unused);
            }
        }.scan(body, null);
        return found[0];
    }

    private static boolean assigns(Compilation compilation, TreePath body, Element variable) {
        return new Support(compilation).assignedLocals(body).contains(variable);
    }

    /** Why a break or continue in the body can leave this loop, or null. */
    private static String exitsLoop(Tree body) {
        String[] result = new String[1];
        new com.sun.source.util.TreeScanner<Void, int[]>() {
            @Override
            public Void visitBreak(BreakTree node, int[] depth) {
                if (node.getLabel() == null && depth[0] == 0) {
                    result[0] = "A break leaves the loop.";
                }
                return null;
            }

            @Override
            public Void visitContinue(ContinueTree node, int[] depth) {
                if (node.getLabel() == null && depth[1] == 0) {
                    result[0] = "A continue targets the loop.";
                }
                return null;
            }

            private Void nested(Tree node, int[] depth, boolean isLoop, java.util.function.Supplier<Void> scan) {
                int[] inner = {depth[0] + 1, depth[1] + (isLoop ? 1 : 0)};
                return null;
            }

            @Override
            public Void visitForLoop(ForLoopTree node, int[] depth) {
                return super.visitForLoop(node, new int[] {depth[0] + 1, depth[1] + 1});
            }

            @Override
            public Void visitEnhancedForLoop(EnhancedForLoopTree node, int[] depth) {
                return super.visitEnhancedForLoop(node, new int[] {depth[0] + 1, depth[1] + 1});
            }

            @Override
            public Void visitWhileLoop(WhileLoopTree node, int[] depth) {
                return super.visitWhileLoop(node, new int[] {depth[0] + 1, depth[1] + 1});
            }

            @Override
            public Void visitDoWhileLoop(DoWhileLoopTree node, int[] depth) {
                return super.visitDoWhileLoop(node, new int[] {depth[0] + 1, depth[1] + 1});
            }

            @Override
            public Void visitSwitch(SwitchTree node, int[] depth) {
                return super.visitSwitch(node, new int[] {depth[0] + 1, depth[1]});
            }

            @Override
            public Void visitLambdaExpression(LambdaExpressionTree node, int[] depth) {
                return super.visitLambdaExpression(node, new int[] {1, 1});
            }

            @Override
            public Void visitClass(ClassTree node, int[] depth) {
                return super.visitClass(node, new int[] {1, 1});
            }
        }.scan(body, new int[] {0, 0});
        return result[0];
    }

    private static Outcome refuse(String code, String message, String file, int at) {
        return Outcome.refuse(code, message, file, at, at);
    }
}
