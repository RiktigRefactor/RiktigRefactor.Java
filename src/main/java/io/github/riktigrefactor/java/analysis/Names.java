package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import java.util.Set;
import javax.lang.model.element.ExecutableElement;

/** Helpers that decide whether a new name might collide with a name already written nearby. */
public final class Names {
    /** Names of members that serialization and finalization look up. */
    public static final Set<String> LOOKED_UP_BY_THE_RUNTIME = Set.of(
            "serialVersionUID",
            "serialPersistentFields",
            "writeObject",
            "readObject",
            "readObjectNoData",
            "writeReplace",
            "readResolve",
            "finalize");

    private Names() {}

    /**
     * Whether a member or class with the name could clash with one that the compiler generates, such as
     * {@code $assertionsDisabled}. The clash appears only when class files are written, after the tool's own check.
     */
    public static boolean mayClashWithGeneratedName(String name) {
        return name.contains("$");
    }

    /**
     * The refusal to change the signature of a method that is found from outside by its name and signature: the change
     * could hide the method from the runtime, or make the runtime find it. Null when the name is an ordinary one.
     */
    public static Outcome refusalToChangeSignature(ExecutableElement method, String file, int at) {
        String name = method.getSimpleName().toString();
        if ("main".equals(name)) {
            return Outcome.refuse(
                    RefusalCodes.ENTRY_POINT,
                    "The java launcher finds 'main' by its name and signature, so changing the signature could add or remove a program entry point.",
                    file,
                    at,
                    at);
        }
        if (LOOKED_UP_BY_THE_RUNTIME.contains(name)) {
            return Outcome.refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The Java runtime finds methods named '" + name
                            + "' by name and signature (serialization or finalization).",
                    file,
                    at,
                    at);
        }
        return null;
    }

    /** Whether the identifier is written anywhere in [start, end) of the file. */
    public static boolean written(Compilation compilation, String file, long start, long end, String name) {
        for (Token token : compilation.tokensByFile.get(file)) {
            if (token.kind() == Token.Kind.IDENTIFIER
                    && token.start() >= start
                    && token.start() < end
                    && token.text().equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the identifier is written anywhere in the workspace. */
    public static boolean writtenAnywhere(Compilation compilation, String name) {
        for (String file : compilation.tokensByFile.keySet()) {
            if (written(compilation, file, 0, Long.MAX_VALUE, name)) {
                return true;
            }
        }
        return false;
    }

    /** The innermost method declaration around the path, or null. */
    public static TreePath enclosingMethod(TreePath path) {
        for (TreePath p = path; p != null; p = p.getParentPath()) {
            Tree leaf = p.getLeaf();
            if (leaf instanceof MethodTree) {
                return p;
            }
            if (leaf instanceof com.sun.source.tree.ClassTree) {
                return null;
            }
        }
        return null;
    }

    /** The indentation of the line a position is on, when only whitespace comes before the position on that line. */
    public static String indentationBefore(String text, int position) {
        int lineStart = text.lastIndexOf('\n', position - 1) + 1;
        String indentation = text.substring(lineStart, position);
        return indentation.isBlank() ? indentation : null;
    }
}
