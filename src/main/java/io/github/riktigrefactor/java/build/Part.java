package io.github.riktigrefactor.java.build;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Source files that the build compiles together, such as the tests of one module.
 *
 * @param name how messages name it: the directory that its classes go to
 * @param files the files, by their names in the workspace
 * @param output the number of the directory that its classes go to; several parts can share one
 * @param processorPath null when the build runs no annotation processors
 */
record Part(
        int number,
        String name,
        List<String> files,
        int output,
        CompilerArguments arguments,
        List<Entry> classPath,
        List<Entry> modulePath,
        List<Entry> processorPath,
        Map<String, List<Entry>> patchedModules) {

    /** A place on a class path. */
    sealed interface Entry {}

    /** Classes that do not come from the workspace's Java code. */
    record Library(Path path) implements Entry {}

    /** The directory with this number, which the classes of one or more parts go to. */
    record Output(int number) implements Entry {}

    /** Sources of the part itself, which it adds to a module. */
    record Sources(Path directory) implements Entry {}

    boolean uses(int output) {
        Stream<Entry> entries = Stream.of(
                        classPath, modulePath, processorPath == null ? List.<Entry>of() : processorPath)
                .flatMap(List::stream);
        return this.output == output
                || Stream.concat(entries, patchedModules.values().stream().flatMap(List::stream))
                        .anyMatch(entry -> entry instanceof Output other && other.number() == output);
    }
}
