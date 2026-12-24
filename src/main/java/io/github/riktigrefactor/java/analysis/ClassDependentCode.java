package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.AssertTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.Set;
import javax.lang.model.element.Element;

/**
 * Code that does something else when it is written in another class, though each of its names means the same there: an
 * {@code assert}, which is on or off for a class, and reflection, which has the access rights of the class that calls.
 */
public final class ClassDependentCode {
    private static final Set<String> CHECKS_THE_CALLING_CLASS = Set.of(
            "java.lang.Class.newInstance",
            "java.lang.invoke.MethodHandles.lookup",
            "java.lang.reflect.AccessibleObject.canAccess",
            "java.lang.reflect.AccessibleObject.setAccessible",
            "java.lang.reflect.AccessibleObject.trySetAccessible",
            "java.lang.reflect.Constructor.newInstance",
            "java.lang.reflect.Constructor.setAccessible",
            "java.lang.reflect.Method.invoke",
            "java.lang.reflect.Method.setAccessible",
            "java.lang.reflect.Field.setAccessible");

    private ClassDependentCode() {}

    /** Why the code can't be written in another class, or null. */
    public static String problem(Compilation compilation, TreePath code) {
        String[] problem = new String[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitAssert(AssertTree tree, Void unused) {
                problem[0] = "The code has an `assert`, which the options of the virtual machine turn on or off for"
                        + " each class.";
                return null;
            }

            @Override
            public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
                Element method = compilation.trees.getElement(getCurrentPath());
                check(method);
                boolean asksForItsOwnClass = tree.getMethodSelect() instanceof MemberSelectTree select
                        && select.getIdentifier().contentEquals("getClass")
                        && isAnonymousClass(select.getExpression());
                if (asksForItsOwnClass) {
                    problem[0] = "The code creates an anonymous class to find the class that it is written in.";
                }
                return super.visitMethodInvocation(tree, unused);
            }

            @Override
            public Void visitMemberReference(MemberReferenceTree tree, Void unused) {
                check(compilation.trees.getElement(getCurrentPath()));
                return super.visitMemberReference(tree, unused);
            }

            private void check(Element method) {
                if (method != null && checksTheCallingClass(method)) {
                    problem[0] = "The code calls '" + method.getSimpleName()
                            + "', which has the access rights of the class that it is called in.";
                }
            }
        }.scan(code, null);
        return problem[0];
    }

    private static boolean isAnonymousClass(ExpressionTree tree) {
        Tree inner = Support.unparenthesized(tree);
        return inner instanceof NewClassTree creation && creation.getClassBody() != null;
    }

    private static boolean checksTheCallingClass(Element method) {
        String owner = method.getEnclosingElement().toString();
        String name = method.getSimpleName().toString();
        boolean readsOrWritesAField = "java.lang.reflect.Field".equals(owner)
                && name.matches("(get|set)(Boolean|Byte|Char|Short|Int|Long|Float|Double)?");
        boolean makesAFieldUpdater = "newUpdater".equals(name) && owner.startsWith("java.util.concurrent.atomic.");
        return readsOrWritesAField || makesAFieldUpdater || CHECKS_THE_CALLING_CLASS.contains(owner + "." + name);
    }
}
