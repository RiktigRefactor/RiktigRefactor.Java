package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.lang.model.type.TypeMirror;

/**
 * A serialized lambda or method reference is found again by the name of a method (java.lang.invoke.SerializedLambda).
 * The compiler makes that of a lambda from the names of the method around it and of what it captures.
 */
public final class SerializedLambdas {
    private SerializedLambdas() {}

    /** A class whose lambdas, serialized before the edits, would not be found after them; or null. */
    public static String lostIn(Compilation original, Compilation edited) {
        if (!hasOne(original)) {
            return null;
        }
        Map<String, Set<String>> before = ClassFiles.of(original).namesOfSerializedLambdas();
        Map<String, Set<String>> after = ClassFiles.of(edited).namesOfSerializedLambdas();
        return before.entrySet().stream()
                .filter(names -> !names.getValue().equals(after.get(names.getKey())))
                .map(names -> names.getKey().replace('/', '.'))
                .findFirst()
                .orElse(null);
    }

    private static boolean hasOne(Compilation compilation) {
        TypeMirror serializable =
                compilation.elements.getTypeElement("java.io.Serializable").asType();
        AtomicBoolean found = new AtomicBoolean();
        for (var unit : compilation.unitsByFile.values()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitLambdaExpression(LambdaExpressionTree lambda, Void unused) {
                    check();
                    return super.visitLambdaExpression(lambda, unused);
                }

                @Override
                public Void visitMemberReference(MemberReferenceTree reference, Void unused) {
                    check();
                    return super.visitMemberReference(reference, unused);
                }

                private void check() {
                    TypeMirror type = compilation.trees.getTypeMirror(getCurrentPath());
                    if (type != null && compilation.types.isSubtype(type, serializable)) {
                        found.set(true);
                    }
                }
            }.scan(new TreePath(unit), null);
        }
        return found.get();
    }
}
