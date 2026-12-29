package io.github.riktigrefactor.java.changecomment;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Recognizes the comments that linters, editors and other tools read, anywhere in a comment, as in {@code // why //
 * NOSONAR}. {@code docs/change-comment.md} lists them for users, with a source for each, and a test compares it with
 * this list.
 */
final class CommentsOfTools {
    private record Tool(String name, Pattern pattern) {
        Tool(String name, String pattern) {
            this(name, Pattern.compile(pattern));
        }
    }

    /** What a comment starts with, also inside another one. */
    private static final String SIGN = "(?://|/\\*)[/*]*\\s*";

    private static final List<Tool> TOOLS = List.of(
            new Tool("Eclipse", "\\$(?:NON-NLS-\\d+|FALL-THROUGH|CASES-OMITTED|IDENTITY-COMPARISON)\\$"),
            new Tool("a formatter", "@formatter:(?:off|on)\\b|\\bspotless:(?:off|on)\\b|\\bMOE:"),
            new Tool(
                    "a linter",
                    "(?i:\\bcheckstyle[:.]\\s*(?:off|on|suppress|ignore|stop|start|resume|disable|enable)\\b)"
                            + "|\\bSUPPRESS CHECKSTYLE\\b|\\bCS(?:OFF|ON)\\b|@checkstyle\\b|@noinspection\\b"
                            + "|\\bNOPMD\\b|\\bCPD-(?:OFF|ON)\\b|(?i:\\bfalls?.?thr(?:u|ough)\\b)|\\bskipcq\\b|//-V\\d"
                            + "|/\\*\\s*\\w+\\s*=\\s*\\*/"),
            new Tool(
                    "an editor",
                    SIGN + "(?:noinspection\\b|language\\s*=|</?editor-fold\\b|vim?:\\s*(?:set?\\b|\\w+=)"
                            + "|-\\*-.*-\\*-)|//\\s*#?(?:end)?region\\b|\\bGEN-(?:BEGIN|END|FIRST|LAST|LINE)\\b"),
            new Tool(
                    "a security scanner",
                    "\\bNOSONAR\\b|\\bnosemgrep\\b|\\bgitleaks:allow\\b|\\bpragma:\\s*allowlist\\b|\\b(?:lgtm|codeql)\\s*\\["),
            new Tool("a spelling checker", "(?i:\\b(?:cspell|spell-?checker)\\s*:|\\bcodespell:ignore\\b)"),
            new Tool("a coverage tool", "\\bCLOVER:(?:OFF|ON|FLUSH)\\b"),
            new Tool(
                    "a documentation tool",
                    SIGN + "(?:begin-snippet\\b|end-snippet\\b)|//\\s*@(?:start|end|highlight|replace|link)\\b"
                            + "|\\b(?:tag|end)::[^\\s\\[\\]]+\\[]|\\[(?:START|END) \\w+]"),
            new Tool(
                    "a verifier",
                    "(?://|/\\*)[+-]?@\\s*(?:pure|requires|ensures|invariant|also|assignable|signals"
                            + "|loop_invariant|maintaining|decreases|assume|assert|ghost|model|non_null|nullable|spec_public)\\b"),
            new Tool("a code generator", "@generated\\b|@@protoc_insertion_point\\b"),
            new Tool("a license scanner", "\\bSPDX-[A-Z]"));

    private CommentsOfTools() {}

    static List<String> names() {
        return TOOLS.stream().map(Tool::name).toList();
    }

    /** What reads the comment, or null when nothing that is known does. */
    static String toolThatReads(String comment) {
        return TOOLS.stream()
                .filter(tool -> tool.pattern().matcher(comment).find())
                .map(Tool::name)
                .findFirst()
                .orElse(null);
    }
}
