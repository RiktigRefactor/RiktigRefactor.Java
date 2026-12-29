package io.github.riktigrefactor.java.changecomment;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Token;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Element;

/** Everything that the compiler reads in a file besides comments and the whitespace between tokens. */
final class CodeOutsideComments {
    /** Without those that start with {@code >}, which are separate tokens where a type ends (Java §3.5). */
    private static final Set<String> LONG_OPERATORS = Set.of(
            "++", "--", "&&", "||", "==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "&=", "|=", "^=", "%=", "<<", "<<=",
            "->", "::", "..", "...");

    private CodeOutsideComments() {}

    /** The tokens as the compiler splits them: {@link Lexer} takes each character of an operator for one. */
    static List<String> tokens(String source) {
        List<String> tokens = new ArrayList<>();
        Token last = null;
        for (Token token : Lexer.tokenize(source)) {
            boolean isAdjacent = last != null && last.kind() == Token.Kind.OPERATOR && last.end() == token.start();
            if (isAdjacent && LONG_OPERATORS.contains(tokens.getLast() + token.text())) {
                tokens.add(tokens.removeLast() + token.text());
            } else {
                tokens.add(token.text());
            }
            last = token;
        }
        return tokens;
    }

    /** The syntax tree: each node with its depth, and the numbers of the tokens that it starts and ends with. */
    static List<String> tree(Compilation compilation, String file) {
        CompilationUnitTree unit = compilation.unitsByFile.get(file);
        Map<Long, Integer> startingAt = new HashMap<>();
        Map<Long, Integer> endingAt = new HashMap<>();
        int number = 0;
        for (Token token : compilation.tokensByFile.get(file)) {
            startingAt.put((long) token.start(), number);
            endingAt.put((long) token.end(), number);
            number++;
        }
        List<String> nodes = new ArrayList<>();
        new TreeScanner<Void, Integer>() {
            @Override
            public Void scan(Tree tree, Integer depth) {
                if (tree == null) {
                    return null;
                }
                Integer first = startingAt.get(compilation.start(unit, tree));
                Integer last = endingAt.get(compilation.end(unit, tree));
                nodes.add(depth + " " + tree.getKind() + " " + first + "-" + last);
                return super.scan(tree, depth + 1);
            }
        }.scan(unit, 0);
        return nodes;
    }

    /** Whether each declaration is deprecated, which the compiler also reads in documentation comments. */
    static List<Boolean> deprecations(Compilation compilation, String file) {
        List<Boolean> deprecations = new ArrayList<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null) {
                    Element declared = compilation.trees.getElement(new TreePath(getCurrentPath(), tree));
                    deprecations.add(declared != null && compilation.elements.isDeprecated(declared));
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(compilation.unitsByFile.get(file)), null);
        return deprecations;
    }
}
