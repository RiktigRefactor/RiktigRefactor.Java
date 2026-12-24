package io.github.riktigrefactor.java.analysis;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

/**
 * How to compile sources, as javac's arguments. Without {@code -classpath}, there is nothing on the class path.
 *
 * @param fileOf where to write each source before compiling it, by its name in the workspace, for arguments that name
 *     directories of sources; null when the compiler can read them from memory
 */
public record CompilerSettings(List<String> options, Function<String, Path> fileOf) {
    /** Against the JDK that runs the tool, and nothing else. */
    public static final CompilerSettings JDK_ALONE = new CompilerSettings(List.of(), null);

    public CompilerSettings {
        options = List.copyOf(options);
    }
}
