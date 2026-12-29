package io.github.riktigrefactor.java;

import java.util.Map;

/** The stable warning codes. */
public final class WarningCodes {
    public static final String COMMENT_LOST = "comment-lost";
    public static final String VISIBLE_OUTSIDE_WORKSPACE = "visible-outside-workspace";
    public static final String STRING_MATCHES_NAME = "string-matches-name";
    public static final String DYNAMIC_ACCESS = "dynamic-access";
    public static final String FRAMEWORK_MAY_USE = "framework-may-use";
    public static final String NAME_IN_STRING = "name-in-string";
    public static final String LINK_NOT_UPDATED = "link-not-updated";
    public static final String TOOL_MAY_READ_COMMENT = "tool-may-read-comment";

    public static final String COMMIT_FAILED = "commit-failed";

    /** What a warning says about the change, which decides what its commit message says. */
    public enum Kind {
        /** The tool could not check everything that may use the changed code, so the change is not proven safe. */
        SOMETHING_MAY_BREAK,
        /** The change is safe in the workspace, and only code outside it may have to change too. */
        OUTSIDE_THE_WORKSPACE,
        /** The program is the same, and only tools such as linters may notice the change. */
        OTHER_TOOLS,
        /** It is about comments and documentation, which the program does not have. */
        NOTHING_BREAKS
    }

    static final Map<String, Kind> KINDS = Map.of(
            FRAMEWORK_MAY_USE, Kind.SOMETHING_MAY_BREAK,
            DYNAMIC_ACCESS, Kind.SOMETHING_MAY_BREAK,
            STRING_MATCHES_NAME, Kind.SOMETHING_MAY_BREAK,
            NAME_IN_STRING, Kind.SOMETHING_MAY_BREAK,
            VISIBLE_OUTSIDE_WORKSPACE, Kind.OUTSIDE_THE_WORKSPACE,
            // Added after the commit message is made.
            COMMIT_FAILED, Kind.NOTHING_BREAKS,
            COMMENT_LOST, Kind.NOTHING_BREAKS,
            LINK_NOT_UPDATED, Kind.NOTHING_BREAKS,
            TOOL_MAY_READ_COMMENT, Kind.OTHER_TOOLS);

    private WarningCodes() {}

    /** A code that nobody has classified counts as the worst. */
    public static Kind kindOf(String code) {
        return KINDS.getOrDefault(code, Kind.SOMETHING_MAY_BREAK);
    }
}
