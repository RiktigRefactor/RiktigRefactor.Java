package io.github.riktigrefactor.java;

/** How this tool names itself. */
public final class Tool {
    public static final String NAME = "riktig-java";

    private Tool() {}

    /** The version in the jar's manifest, or {@code unknown} when the tool does not run from its jar. */
    public static String version() {
        String version = Tool.class.getPackage().getImplementationVersion();
        return version == null ? "unknown" : version;
    }
}
