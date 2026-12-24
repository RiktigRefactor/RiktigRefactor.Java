package io.github.riktigrefactor.java.build;

/** Why a workspace can't be refactored as its build compiles it; it becomes a refusal. */
public final class BuildProblem extends Exception {
    private static final long serialVersionUID = 1L;

    private final String code;
    private final String file;
    private final String suggestion;

    BuildProblem(String code, String message, String suggestion) {
        this(code, message, null, suggestion);
    }

    BuildProblem(String code, String message, String file, String suggestion) {
        super(message);
        this.code = code;
        this.file = file;
        this.suggestion = suggestion;
    }

    public String code() {
        return code;
    }

    /** The file of the workspace that the problem is in, or null. */
    public String file() {
        return file;
    }

    /** What to do about it, or null. */
    public String suggestion() {
        return suggestion;
    }
}
