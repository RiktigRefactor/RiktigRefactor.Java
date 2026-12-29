package io.github.riktigrefactor.java.changecomment;

import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Token;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The comments that change what the compiler, a build tool or a launcher makes of the program.
 * {@code docs/change-comment.md} lists them for users, with a source for each.
 */
final class CommentsOfTheLanguage {
    /**
     * A tag at the start of a line of a documentation comment: that of javac, and those that the Maven Plugin Tools and
     * Plexus make the descriptors of plugins and components from.
     */
    private static final Pattern TAG = Pattern.compile("(?m)^[ \\t\\f/*]*@(?:deprecated"
            + "|goal|phase|execute|parameter|component|aggregator|configurator|executionStrategy|inheritByDefault"
            + "|instantiationStrategy|attainAlways|threadSafe|requires[A-Z]\\w*"
            + "|plexus\\.\\w+)\\b");

    /** Code of another language in the body of a native method, for GWT or J2ObjC. */
    private static final Pattern NATIVE_CODE = Pattern.compile("/\\*-(?:HEADER)?[\\[{]");

    /** A directive of JBang, or a line that has the shell run the file. */
    private static final Pattern DIRECTIVE =
            Pattern.compile("//(?:[A-Z]+:)?(?:CDS|COMPILE_OPTIONS|DEPS|DESCRIPTION|DOCS"
                    + "|FILES|GAV|GROOVY|JAVA|JAVAAGENT|JAVAC_OPTIONS|JAVA_OPTIONS|KOTLIN|MAIN|MANIFEST|MODULE"
                    + "|NATIVE_OPTIONS|NOINTEGRATIONS|PREVIEW|REPOS|RUNTIME_OPTIONS|SOURCES)(?:\\s.*)?"
                    + "|//+(?:usr|bin|opt)/.*");

    /** JBang reads the whole line of such an annotation, with the comments on it. */
    private static final Pattern GRAB = Pattern.compile("@Grab(?:Resolver)?\\(");

    private CommentsOfTheLanguage() {}

    /** Whether a line comment is a directive when it is not indented. */
    static boolean isDirective(String comment) {
        return DIRECTIVE.matcher(comment).matches();
    }

    /** The lines of a file that JBang or the shell reads, wherever they are. */
    static List<String> directivesIn(String source) {
        return source.lines()
                .filter(line -> isDirective(line) || GRAB.matcher(line).find())
                .toList();
    }

    /** Whether it is one of the others, which are read as a part of the code beside them. */
    static boolean isRead(WholeComment comment) {
        return isNativeCode(comment)
                || isDocumentation(comment)
                        && TAG.matcher(Lexer.withoutUnicodeEscapes(comment.text()))
                                .find();
    }

    private static boolean isNativeCode(WholeComment comment) {
        return NATIVE_CODE.matcher(comment.text()).find();
    }

    /**
     * Another comment between the same two tokens that is read, and that the edited one could come between, or be taken
     * for a part of. javac looks for {@code @deprecated} in every documentation comment before a declaration, but
     * {@code Elements.getDocComment} and other compilers only in the last.
     *
     * @param isDocumentation whether the edited comment is one, before or after the edit
     */
    static WholeComment besideOneThatIsRead(
            WholeComment edited, boolean isDocumentation, List<WholeComment> comments, List<Token> tokens) {
        int gapStart = 0;
        int gapEnd = Integer.MAX_VALUE;
        for (Token token : tokens) {
            if (token.end() <= edited.start()) {
                gapStart = token.end();
            } else {
                gapEnd = token.start();
                break;
            }
        }
        for (WholeComment other : comments) {
            boolean isBeside = other.start() >= gapStart && other.end() <= gapEnd && other.start() != edited.start();
            // Two Markdown comments are one when nothing is between them, and then the first can hide the tag.
            boolean canBeAffected = isDocumentation || isNativeCode(other) || WholeComment.isMarkdown(other.text());
            if (isBeside && isRead(other) && canBeAffected) {
                return other;
            }
        }
        return null;
    }

    static boolean isDocumentation(WholeComment comment) {
        return comment.text().startsWith("/**") && !comment.text().startsWith("/**/")
                || comment.text().startsWith("///");
    }
}
