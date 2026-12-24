package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import java.util.Set;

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
