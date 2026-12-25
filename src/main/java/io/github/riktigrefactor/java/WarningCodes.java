package io.github.riktigrefactor.java;

import java.util.Set;

/** The stable warning codes. */
public final class WarningCodes {
    public static final String COMMENT_LOST = "comment-lost";
    public static final String VISIBLE_OUTSIDE_WORKSPACE = "visible-outside-workspace";
    public static final String STRING_MATCHES_NAME = "string-matches-name";
    public static final String DYNAMIC_ACCESS = "dynamic-access";

    public static final String FRAMEWORK_MAY_USE = "framework-may-use";
    public static final String NAME_IN_STRING = "name-in-string";
    public static final String LINK_NOT_UPDATED = "link-not-updated";

    /** The tool could not check everything that may use the changed code, so the change is not proven safe. */
    static final Set<String> SOMETHING_MAY_BREAK =
            Set.of(VISIBLE_OUTSIDE_WORKSPACE, FRAMEWORK_MAY_USE, DYNAMIC_ACCESS, STRING_MATCHES_NAME, NAME_IN_STRING);

    /** About comments and documentation, which the program does not have. */
    static final Set<String> NOTHING_BREAKS = Set.of(COMMENT_LOST, LINK_NOT_UPDATED);

    private WarningCodes() {}

    /** Whether a result with the warning is not proven to preserve behavior, as its commit message has to say. */
    public static boolean saysThatSomethingMayBreak(String code) {
        return !NOTHING_BREAKS.contains(code);
    }
}
