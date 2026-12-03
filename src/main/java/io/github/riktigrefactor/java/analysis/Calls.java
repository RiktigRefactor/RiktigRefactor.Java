package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;

/** Every reference to a method in the workspace: the calls that can be rewritten, and any other use. */
public final class Calls {
    /** A call: the file, and the path to its {@link MethodInvocationTree}. */
    public record Site(String file, TreePath invocation) {}

    /** A use of the method that is not a call, such as a method reference; null fields when there is none. */
    public record Other(String file, long start) {}

    public record Result(List<Site> calls, Other other) {}

    private Calls() {}

    public static Result of(Compilation compilation, ExecutableElement method) {
        List<Site> calls = new ArrayList<>();
        Other[] other = new Other[1];
        for (var entry : compilation.unitsByFile.entrySet()) {
            String file = entry.getKey();
            CompilationUnitTree unit = entry.getValue();
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitIdentifier(IdentifierTree node, Void unused) {
                    reference(getCurrentPath(), node);
                    return super.visitIdentifier(node, unused);
                }

                @Override
                public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                    reference(getCurrentPath(), node);
                    return super.visitMemberSelect(node, unused);
                }

                @Override
                public Void visitMemberReference(MemberReferenceTree node, Void unused) {
                    Element element = compilation.trees.getElement(getCurrentPath());
                    if (method.equals(element) && other[0] == null) {
                        other[0] = new Other(file, compilation.start(unit, node));
                    }
                    return super.visitMemberReference(node, unused);
                }

                private void reference(TreePath path, com.sun.source.tree.Tree node) {
                    if (!method.equals(compilation.trees.getElement(path))) {
                        return;
                    }
                    if (path.getParentPath().getLeaf() instanceof MethodInvocationTree invocation
                            && invocation.getMethodSelect() == node) {
                        calls.add(new Site(file, path.getParentPath()));
                    } else if (other[0] == null) {
                        other[0] = new Other(file, compilation.start(unit, node));
                    }
                }
            }.scan(new TreePath(unit), null);
        }
        return new Result(calls, other[0]);
    }
}
