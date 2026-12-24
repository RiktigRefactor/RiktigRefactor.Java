package io.github.riktigrefactor.java;

/**
 * The opt-in that an experimental refactoring needs (the specification's correctness-and-refusal-principles.md
 * #experimental-refactorings). Every refactoring of this tool is experimental.
 */
public final class Experimental {
    private Experimental() {}

    /**
     * The refusal of a request without the option {@code experimental}, or null when it has it.
     *
     * @param optionAsSpelled how the caller's interface spells the option.
     */
    public static Outcome refusalUnlessOptedIn(String refactoring, boolean experimental, String optionAsSpelled) {
        if (experimental) {
            return null;
        }
        return Outcome.refuse(
                RefusalCodes.EXPERIMENTAL_REFACTORING,
                refactoring
                        + " is experimental in this tool: it has not yet earned the trust to run without an opt-in.",
                null,
                0,
                0,
                "Add " + optionAsSpelled + " to run it anyway.");
    }
}
