package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.build.Part.Entry;
import io.github.riktigrefactor.java.build.Part.Library;
import io.github.riktigrefactor.java.build.Part.Output;
import io.github.riktigrefactor.java.build.Part.Sources;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** The parts that a build compiles, and how they use each other. */
final class Parts {
    /** In the order in which the build compiled them. */
    final List<Part> all = new ArrayList<>();

    /** The directories that classes go to, by their number, in the copy that was built. */
    final List<Path> outputs = new ArrayList<>();

    /** The names in the workspace of the files that the build wrote, and where they are. */
    final Map<String, Path> writtenByTheBuild = new LinkedHashMap<>();

    /** Where every other file is, by its name in the workspace. */
    final Map<String, Path> given = new LinkedHashMap<>();

    /** Class files that the build added to an output when it packaged it, such as a module declaration, by name. */
    final Map<Integer, Map<String, byte[]>> addedWhenPackaged = new HashMap<>();

    private final ProjectBuild build;
    private final Path root;

    Parts(ProjectBuild build, Path root) throws IOException, BuildProblem {
        this.build = build;
        this.root = root;
        List<CompilerArguments> compilations = new ArrayList<>();
        Set<Object> seen = new HashSet<>();
        for (Recording recording : build.recordings) {
            CompilerArguments arguments = new CompilerArguments(recording);
            if (arguments.output == null) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The build compiles code without saying where its classes go, which the tool does not support.",
                        null);
            }
            if (seen.add(List.of(arguments.output, new TreeSet<>(arguments.files())))) {
                compilations.add(arguments);
                if (!outputs.contains(arguments.output)) {
                    outputs.add(arguments.output);
                }
            }
        }
        for (CompilerArguments arguments : compilations) {
            all.add(part(all.size(), arguments));
        }
    }

    private Part part(int number, CompilerArguments arguments) throws IOException, BuildProblem {
        List<String> files = new ArrayList<>();
        for (Path file : arguments.files()) {
            files.add(nameOf(file));
        }
        Path output = arguments.output;
        String name = output.startsWith(build.copy())
                ? build.copy().relativize(output).toString().replace('\\', '/')
                : output.toString();
        Map<String, List<Entry>> patched = new LinkedHashMap<>();
        for (var module : arguments.patchedModules.entrySet()) {
            List<Entry> entries = new ArrayList<>();
            for (Path path : module.getValue()) {
                if (outputs.contains(path) || !path.startsWith(build.copy())) {
                    entries.addAll(entries(List.of(path)));
                } else {
                    entries.add(new Sources(path));
                }
            }
            patched.put(module.getKey(), entries);
        }
        List<Path> processorPath = Processors.areUsedBy(arguments)
                ? arguments.processorPath != null ? arguments.processorPath : arguments.classPath
                : null;
        return new Part(
                number,
                name,
                files,
                outputs.indexOf(output),
                arguments,
                entries(arguments.classPath),
                entries(arguments.modulePath),
                processorPath == null ? null : entries(processorPath),
                patched);
    }

    private String nameOf(Path file) throws BuildProblem {
        boolean isInCopy = file.startsWith(build.copy());
        Path relative = isInCopy ? build.copy().relativize(file) : null;
        Path place = isInCopy ? build.top.resolve(relative) : file;
        String name = (place.startsWith(build.top) ? root.relativize(place) : place)
                .toString()
                .replace('\\', '/');
        if (isInCopy && !build.givenFiles.contains(relative)) {
            if (!Files.isRegularFile(file)) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The build compiled " + name + ", which it wrote and has deleted since.",
                        null);
            }
            writtenByTheBuild.put(name, file);
        } else {
            given.put(name, place);
        }
        return name;
    }

    private List<Entry> entries(List<Path> paths) throws IOException, BuildProblem {
        Set<Entry> entries = new LinkedHashSet<>();
        for (Path path : paths) {
            if (outputs.contains(path)) {
                entries.add(new Output(outputs.indexOf(path)));
            } else if (path.startsWith(build.copy()) && Files.isRegularFile(path)) {
                packaged(path).forEach(output -> entries.add(new Output(output)));
            } else if (Files.exists(path)) {
                entries.add(new Library(path));
            }
        }
        return new ArrayList<>(entries);
    }

    /** The outputs whose classes a jar that the build made has. */
    private Set<Integer> packaged(Path jarFile) throws IOException, BuildProblem {
        Set<Integer> found = new TreeSet<>();
        Map<String, byte[]> added = new HashMap<>();
        int classes = 0;
        try (JarFile jar = new JarFile(jarFile.toFile())) {
            for (JarEntry entry : jar.stream().toList()) {
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream in = jar.getInputStream(entry)) {
                    bytes = in.readAllBytes();
                }
                int output = 0;
                while (output < outputs.size() && !holds(outputs.get(output), entry.getName(), bytes)) {
                    output++;
                }
                if (output == outputs.size() && !ForeignClasses.isCompiledFromJava(bytes)) {
                    added.put(entry.getName(), bytes);
                    continue;
                }
                if (output == outputs.size()) {
                    throw notAttributable(jarFile, entry.getName() + " is not a class that it compiled from Java code");
                }
                classes++;
                found.add(output);
            }
        }
        if (!added.isEmpty()) {
            if (found.size() != 1) {
                throw notAttributable(jarFile, added.keySet().iterator().next() + " is not compiled from Java code");
            }
            addedWhenPackaged
                    .computeIfAbsent(found.iterator().next(), output -> new HashMap<>())
                    .putAll(added);
        }
        int compiled = 0;
        for (int output : found) {
            try (var files = Files.walk(outputs.get(output))) {
                compiled += (int)
                        files.filter(file -> file.toString().endsWith(".class")).count();
            }
        }
        if (compiled != classes) {
            throw notAttributable(jarFile, "it lacks some of the classes that were compiled for it");
        }
        return found;
    }

    private BuildProblem notAttributable(Path jarFile, String reason) {
        return new BuildProblem(
                RefusalCodes.SEPARATE_COMPILATIONS,
                "The build makes " + build.copy().relativize(jarFile).toString().replace('\\', '/')
                        + " and compiles other code against it, but the tool can't tell what is in it: " + reason + ".",
                null);
    }

    private static boolean holds(Path directory, String name, byte[] bytes) throws IOException {
        Path file = directory.resolve(name);
        return Files.isRegularFile(file) && Arrays.equals(Files.readAllBytes(file), bytes);
    }

    /** The parts that compile one of the files. */
    Set<Part> compiling(Set<String> files) {
        Set<Part> parts = new LinkedHashSet<>();
        for (Part part : all) {
            if (part.files().stream().anyMatch(files::contains)) {
                parts.add(part);
            }
        }
        return parts;
    }

    /** These, and every part that uses them, directly or not. */
    Set<Part> withThoseThatUse(Set<Part> parts) {
        Set<Part> result = new LinkedHashSet<>(parts);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Part part : all) {
                if (!result.contains(part) && result.stream().anyMatch(used -> part.uses(used.output()))) {
                    result.add(part);
                    grew = true;
                }
            }
        }
        return result;
    }

    /** These, and every part that they use, directly or not, in the order of the build. */
    List<Part> withWhatTheyUse(Set<Part> parts) {
        Set<Part> result = new HashSet<>(parts);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Part part : all) {
                if (!result.contains(part) && result.stream().anyMatch(user -> user.uses(part.output()))) {
                    result.add(part);
                    grew = true;
                }
            }
        }
        return all.stream().filter(result::contains).toList();
    }
}
