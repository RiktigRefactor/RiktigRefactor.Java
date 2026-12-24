package io.github.riktigrefactor.java;

/** A request that can't be carried out as it is written, such as one that names a file that the workspace lacks. */
public final class InputException extends Exception {
    private static final long serialVersionUID = 1L;

    private final String missing;

    public InputException(String message) {
        super(message);
        this.missing = null;
    }

    private InputException(String message, String missing) {
        super(message);
        this.missing = missing;
    }

    static InputException missing(String part) {
        return new InputException("Missing " + part, part);
    }

    /** The part of the request that is missing, or null, so that an interface can name it in its own spelling. */
    public String missing() {
        return missing;
    }
}
