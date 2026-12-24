package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.analysis.CompilerSettings;
import io.github.riktigrefactor.java.analysis.Program;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import javax.tools.Diagnostic;

/** Runs a part's annotation processors, to tell what they generate from code. */
final class Processors {
    private static final String SERVICE = "META-INF/services/javax.annotation.processing.Processor";
    /** The first Java that runs no processors unless it is told to. */
    private static final int FIRST_THAT_ASKS_FOR_THEM = 23;

    /** Says when, and by which Java, a file was generated. */
    private static final Pattern GENERATED =
            Pattern.compile("@\\s*(?:[\\w.\\s]+\\.\\s*)?Generated\\s*\\((?:[^()\"]|\"(?:[^\"\\\\]|\\\\.)*\")*\\)");

    private Processors() {}

    /** Whether the build ran, or could have run, processors in this compilation. */
    static boolean areUsedBy(CompilerArguments arguments) {
        if ("none".equals(arguments.proc)) {
            return false;
        }
        if (arguments.processorPath != null) {
            return arguments.processors != null
                    || arguments.processorPath.stream().anyMatch(Processors::offersOne);
        }
        boolean isAskedFor = arguments.processors != null || arguments.proc != null;
        return (isAskedFor || arguments.javaVersion() < FIRST_THAT_ASKS_FOR_THEM)
                && (arguments.processors != null || arguments.classPath.stream().anyMatch(Processors::offersOne));
    }

    private static boolean offersOne(Path path) {
        if (Files.isDirectory(path)) {
            return Files.isRegularFile(path.resolve(SERVICE));
        }
        if (!Files.isRegularFile(path)) {
            return false;
        }
        try (JarFile jar = new JarFile(path.toFile())) {
            return jar.getEntry(SERVICE) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Whether Lombok is among them. It adds members to the classes that the compiler reads, instead of generating
     * files, so neither the code nor anything else that the tool sees tells what those classes have.
     */
    static boolean includeLombok(List<Path> path) {
        return path.stream().anyMatch(place -> {
            if (!Files.isRegularFile(place)) {
                return false;
            }
            try (JarFile jar = new JarFile(place.toFile())) {
                return jar.getEntry("lombok/Lombok.class") != null;
            } catch (IOException e) {
                return false;
            }
        });
    }

    /** What the processors generate from the sources, by a name relative to the output. */
    static Map<String, String> run(Part part, Map<String, String> sources, CompilerSettings settings, Path scratch)
            throws IOException, BuildProblem {
        Path generated = Files.createTempDirectory(scratch, "generated");
        List<String> options = new ArrayList<>(settings.options());
        options.remove("-proc:none");
        options.addAll(List.of("-proc:only", "-s", generated.toString(), "-d", generated.toString()));
        options.addAll(part.arguments().processorOptions);
        if (part.arguments().processors != null) {
            options.addAll(List.of("-processor", part.arguments().processors));
        }
        List<Diagnostic<?>> errors = Program.of(sources, settings).compile(options);
        if (!errors.isEmpty()) {
            throw new BuildProblem(
                    RefusalCodes.ANNOTATION_PROCESSOR,
                    "The tool could not run the annotation processors of " + part.name() + ": "
                            + errors.getFirst().getMessage(null),
                    null);
        }
        return filesIn(generated);
    }

    static Map<String, String> filesIn(Path directory) throws IOException {
        Map<String, String> files = new TreeMap<>();
        if (!Files.isDirectory(directory)) {
            return files;
        }
        try (var found = Files.walk(directory)) {
            for (Path file : found.filter(Files::isRegularFile).toList()) {
                files.put(
                        directory.relativize(file).toString().replace('\\', '/'),
                        new String(
                                Files.readAllBytes(file),
                                file.toString().endsWith(".class")
                                        ? StandardCharsets.ISO_8859_1
                                        : StandardCharsets.UTF_8));
            }
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return files;
    }

    /** The first file that is not the same in both, or null. */
    static String difference(Map<String, String> before, Map<String, String> after) {
        for (var file : before.entrySet()) {
            String other = after.get(file.getKey());
            if (other == null || !withoutItsMaker(file.getValue()).equals(withoutItsMaker(other))) {
                return file.getKey();
            }
        }
        return after.keySet().stream()
                .filter(name -> !before.containsKey(name))
                .findFirst()
                .orElse(null);
    }

    static String withoutItsMaker(String text) {
        return GENERATED.matcher(text).replaceAll("@Generated").replace("\r\n", "\n");
    }
}
