package io.github.riktigrefactor.java.build;

import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.Workspace;
import io.github.riktigrefactor.java.analysis.DeclaredNames;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Program;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Token;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A workspace that Maven or Gradle builds, as its own build compiles it: in parts, each with its own class path and
 * options. A refactoring works on a program of all the parts that can matter to it, and its result is then checked in
 * each part alone, compiled as the build does.
 */
public final class BuiltWorkspace implements AutoCloseable {
    private static final Pattern SAYS_THAT_IT_IS_GENERATED = Pattern.compile(
            "do not (?:edit|modify)|(?:auto|automatically)?[- ]?generated (?:by|from|file|code|source)|@generated",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECTORY_FOR_GENERATED_CODE =
            Pattern.compile("(?:^|/)(?:generated|src-gen|gen-src)[^/]*/");

    private static final int MOST_BUILDS_TO_NAME = 5;

    private final ProjectBuild build;
    private final Parts parts;
    /** The sources of the workspace itself. */
    private final Map<String, String> ownSources;
    /** The texts of the .java files of the project around the workspace, and the names of its other files. */
    private final Map<String, String> restSources = new LinkedHashMap<>();

    private final List<String> restOtherFiles = new ArrayList<>();
    /** The texts of the other files that the build compiles. */
    private final Map<String, String> otherSources = new LinkedHashMap<>();

    private final Path scratch;
    private final Consumer<String> progress;
    private Compilations compilations;
    private List<Part> inProgram = List.of();

    private BuiltWorkspace(
            ProjectBuild build, Parts parts, Map<String, String> ownSources, Path scratch, Consumer<String> progress)
            throws IOException, BuildProblem {
        this.build = build;
        this.parts = parts;
        this.ownSources = ownSources;
        this.scratch = scratch;
        this.progress = progress;
        for (Part part : parts.all) {
            boolean isUtf8 = part.arguments().readsAsUtf8();
            for (String file : part.files()) {
                String text = ownSources.get(file);
                if (text == null) {
                    Path place = parts.writtenByTheBuild.getOrDefault(file, parts.given.get(file));
                    text = new String(Files.readAllBytes(place), StandardCharsets.UTF_8);
                    otherSources.put(file, text);
                }
                if (!isUtf8 && text.chars().anyMatch(c -> c > 127)) {
                    throw new BuildProblem(
                            RefusalCodes.INPUT_HAS_ERRORS,
                            "The build reads the source files as " + part.arguments().encoding + ", and " + file
                                    + " has characters that this encoding reads in another way than UTF-8, the only"
                                    + " encoding that the tool reads.",
                            "Set the encoding of the build to UTF-8, and convert the files.");
                }
            }
        }
    }

    /**
     * Learns from the workspace's build how it is compiled, or returns null when it has no build file.
     *
     * @param workspace the workspace as it was named: its directory, or a build file in it
     * @param sources the .java files of the workspace
     * @param progress is told when a build starts
     * @throws InputException when the workspace is not the directory to open, and names the one that is
     */
    public static BuiltWorkspace open(Path workspace, Path root, Map<String, String> sources, Consumer<String> progress)
            throws IOException, BuildProblem, InputException {
        BuildTool tool = BuildTool.of(workspace, root);
        Path directory = root.toRealPath();
        if (tool == null) {
            checkThatNoProjectHasItAsSources(directory);
            checkThatNoBuildIsOnlyBelow(root, sources.keySet());
            return null;
        }
        // Only the build of the whole project tells what else uses a module.
        Path project = EnclosingProject.including(tool, directory);
        checkThatNoBuildElsewhereHasIt(tool, directory, project);
        // The rest of the project can name what the workspace declares, also where the build leaves it out.
        Workspace whole = project.equals(directory) ? null : Workspace.load(project);
        ProjectBuild build = ProjectBuild.of(tool, project, progress);
        Path scratch = Files.createTempDirectory("riktig-java").toRealPath();
        try {
            Parts parts = new Parts(build, directory);
            if (whole != null) {
                checkThatItsCodeIsCompiled(parts, sources.keySet(), tool, project);
                checkThatNothingOutsideUses(parts, sources.keySet(), tool, project);
            }
            BuiltWorkspace built = new BuiltWorkspace(build, parts, sources, scratch, progress);
            if (whole != null) {
                built.addTheRestOf(whole, directory);
            }
            return built;
        } catch (IOException | BuildProblem | InputException | RuntimeException e) {
            ProjectFiles.deleteRecursively(scratch);
            build.close();
            throw e;
        }
    }

    private static void checkThatNoProjectHasItAsSources(Path directory) throws IOException, InputException {
        Path project = EnclosingProject.ofSources(directory);
        if (project != null) {
            throw new InputException("The workspace is source code of the project in " + project
                    + ", and only that project's build tells how it is compiled and what else uses it. Use " + project
                    + " as the workspace.");
        }
    }

    private static void checkThatNoBuildElsewhereHasIt(BuildTool tool, Path directory, Path project)
            throws IOException, BuildProblem {
        Path listing = EnclosingProject.listingFromElsewhere(tool, directory, project);
        if (listing != null) {
            throw new BuildProblem(
                    RefusalCodes.INPUT_HAS_ERRORS,
                    "The build in " + listing
                            + " has the workspace as a module, though it is not in a directory around it. The tool does"
                            + " not support that, because it would miss the uses in the other modules.",
                    null);
        }
    }

    private static void checkThatItsCodeIsCompiled(Parts parts, Set<String> sources, BuildTool tool, Path project)
            throws BuildProblem {
        if (!sources.isEmpty() && parts.compiling(sources).isEmpty()) {
            throw new BuildProblem(
                    RefusalCodes.INPUT_HAS_ERRORS,
                    "The " + tool.displayName() + " build in " + project
                            + " does not compile the Java code of the workspace.",
                    "If only a profile that is not active has it as a module, activate the profile, such as with -P in"
                            + " .mvn/maven.config.");
        }
    }

    /** Adds the files of the project that are not in the workspace, by the names that lead to them from there. */
    private void addTheRestOf(Workspace whole, Path directory) {
        whole.sources().forEach((file, text) -> {
            Path place = whole.root().resolve(file);
            if (!place.startsWith(directory)) {
                restSources.put(nameFrom(directory, place), text);
            }
        });
        for (String file : whole.otherFiles()) {
            Path place = whole.root().resolve(file);
            if (!place.startsWith(directory)) {
                restOtherFiles.add(nameFrom(directory, place));
            }
        }
    }

    private static String nameFrom(Path directory, Path file) {
        return directory.relativize(file).toString().replace('\\', '/');
    }

    private static void checkThatNothingOutsideUses(Parts parts, Set<String> sources, BuildTool tool, Path project)
            throws InputException {
        Set<Part> own = parts.compiling(sources);
        Set<Part> users = parts.withThoseThatUse(own);
        users.removeAll(own);
        // Seen from the workspace, the names of the project's other files lead up and out of it.
        if (users.stream().anyMatch(part -> part.files().stream().anyMatch(file -> file.startsWith("../")))) {
            throw new InputException("The " + tool.displayName() + " build in " + project
                    + " also compiles code outside the workspace that uses it, whose uses would be missed. Use "
                    + project + " as the workspace.");
        }
    }

    /** Without the builds below, their code would be compiled without its libraries. */
    private static void checkThatNoBuildIsOnlyBelow(Path root, Set<String> sources) throws InputException {
        Set<String> builds = new TreeSet<>();
        for (String source : sources) {
            for (int end = source.indexOf('/'); end >= 0; end = source.indexOf('/', end + 1)) {
                String directory = source.substring(0, end);
                if (BuildTool.hasABuildFile(root.resolve(directory))) {
                    builds.add(directory);
                    break;
                }
            }
        }
        if (builds.isEmpty()) {
            return;
        }
        String named = builds.stream().limit(MOST_BUILDS_TO_NAME).collect(Collectors.joining(", "));
        int more = builds.size() - MOST_BUILDS_TO_NAME;
        throw new InputException("There is no Maven or Gradle build in " + root
                + " itself, only in directories below it. Use one of these as the workspace: " + named
                + (more > 0 ? " and " + more + " more" : "") + ".");
    }

    /** Such as {@code Maven}. */
    public String tool() {
        return build.tool().displayName();
    }

    /** The parts that the build compiles, by the directories that their classes go to, with their numbers of files. */
    public Map<String, Integer> parts() {
        Map<String, Integer> result = new LinkedHashMap<>();
        parts.all.forEach(part -> result.merge(part.name(), part.files().size(), Integer::sum));
        return result;
    }

    /** The texts of the files that the build compiles and that are not the workspace's own, such as generated ones. */
    public Map<String, String> otherSources() {
        return otherSources;
    }

    /**
     * The program for a refactoring at places in the files: every part that compiles one of them or uses such a part,
     * and all that these use.
     */
    public Program programFor(Set<String> files) throws IOException, BuildProblem {
        for (String file : files) {
            if (parts.compiling(Set.of(file)).isEmpty()) {
                throw new BuildProblem(
                        RefusalCodes.INPUT_HAS_ERRORS,
                        "The " + tool() + " build does not compile this file, so its meaning can't be known.",
                        file,
                        "Add the file to the build, or use as the workspace the directory of the build that compiles it.");
            }
        }
        inProgram = parts.withWhatTheyUse(parts.withThoseThatUse(parts.compiling(files)));
        Map<String, String> texts = new LinkedHashMap<>(otherSources);
        texts.putAll(ownSources);
        compilations = new Compilations(build, parts, inProgram, texts, scratch);
        Program program = compilations.program();
        otherSources.putAll(compilations.generatedSources());
        return program;
    }

    /**
     * The .java files of the workspace and of the project around it that are not in the program, and the other files of
     * that project, all of which may name what is in the program.
     */
    public List<String> filesOutsideTheProgram() {
        Set<String> compiled =
                inProgram.stream().flatMap(part -> part.files().stream()).collect(Collectors.toSet());
        List<String> files = new ArrayList<>(Stream.concat(ownSources.keySet().stream(), restSources.keySet().stream())
                .filter(file -> !compiled.contains(file))
                .toList());
        files.addAll(restOtherFiles);
        return files;
    }

    /** The texts of the .java files of the workspace and the project around it that no part of the build has. */
    public Map<String, String> uncompiledFiles() {
        Map<String, String> uncompiled = new LinkedHashMap<>(restSources);
        uncompiled.putAll(ownSources);
        parts.all.forEach(part -> uncompiled.keySet().removeAll(part.files()));
        return uncompiled;
    }

    /** The files that the program has to be made for too, because the edits change them and parts outside it use them. */
    public Set<String> filesWhoseUsesAreMissing(Outcome.Success success) {
        Set<String> edited = new HashSet<>(TextEdit.byFile(success.edits()).keySet());
        edited.removeIf(
                file -> new HashSet<>(inProgram).containsAll(parts.withThoseThatUse(parts.compiling(Set.of(file)))));
        return edited;
    }

    /** The outcome, or a refusal of it when it edits a file that is not the user's to edit. */
    public Outcome checkThatFilesMayBeEdited(Outcome.Success success) {
        for (String file : TextEdit.byFile(success.edits()).keySet()) {
            String reason = whyItIsNotEdited(file);
            if (reason != null) {
                return refusal(new BuildProblem(
                        RefusalCodes.GENERATED_CODE,
                        "The change would have to edit this file, which " + reason + ".",
                        file,
                        "Change what the file is made from, or do this refactoring by hand."));
            }
        }
        for (TextEdit edit : success.edits()) {
            for (Part part : parts.compiling(Set.of(edit.file()))) {
                if (!part.arguments().readsAsUtf8() && edit.newText().chars().anyMatch(c -> c > 127)) {
                    return refusal(new BuildProblem(
                            RefusalCodes.INPUT_HAS_ERRORS,
                            "The build reads the source files as " + part.arguments().encoding
                                    + ", which reads '" + edit.newText()
                                    + "' in another way than UTF-8, the only encoding that the tool writes.",
                            edit.file(),
                            "Set the encoding of the build to UTF-8, or choose a name of ASCII characters."));
                }
            }
        }
        return success;
    }

    /** The outcome, or a refusal of it when it is wrong in one of the parts as the build compiles them. */
    public Outcome check(Outcome.Success success) throws IOException {
        try {
            compilations.check(success.edits());
            checkCodeThatTheBuildWrites(success.edits());
            return success;
        } catch (BuildProblem problem) {
            return refusal(problem);
        }
    }

    /** A generator can read the code that changes; then the code that it wrote most likely has a name from there. */
    private void checkCodeThatTheBuildWrites(List<TextEdit> edits) throws IOException, BuildProblem {
        Map<String, String> before = new LinkedHashMap<>(ownSources);
        before.keySet().retainAll(TextEdit.byFile(edits).keySet());
        DeclaredNames declared = DeclaredNames.of(before);
        Set<String> names = new HashSet<>();
        declared.types().forEach(type -> names.add(type.simpleName()));
        declared.members().forEach(member -> names.add(member.name()));
        boolean canDepend = false;
        for (String file : parts.writtenByTheBuild.keySet()) {
            canDepend |= Lexer.tokenize(otherSources.get(file)).stream()
                    .anyMatch(token -> token.kind() == Token.Kind.IDENTIFIER
                            ? names.contains(token.text())
                            : token.text().startsWith("\"") && names.stream().anyMatch(token.text()::contains));
        }
        if (!canDepend) {
            return;
        }
        Map<Path, String> edited = new LinkedHashMap<>();
        TextEdit.apply(before, edits)
                .forEach((file, text) -> edited.put(build.top.relativize(parts.given.get(file)), text));
        String different = build.fileThatItWouldWriteInAnotherWay(edited, progress);
        if (different != null) {
            throw new BuildProblem(
                    RefusalCodes.GENERATED_CODE,
                    "The change would alter " + different + ", which the build generates.",
                    null);
        }
    }

    private String whyItIsNotEdited(String file) {
        if (parts.writtenByTheBuild.containsKey(file)) {
            return "the build generates";
        }
        String text = ownSources.get(file);
        if (text == null) {
            return file.contains(Compilations.GENERATED_BY_PROCESSORS)
                    ? "an annotation processor generates"
                    : "is outside the workspace";
        }
        int start = text.indexOf("package ");
        String header = text.substring(0, start < 0 ? Math.min(1000, text.length()) : start);
        boolean isGenerated = DIRECTORY_FOR_GENERATED_CODE.matcher(file).find()
                || SAYS_THAT_IT_IS_GENERATED.matcher(header).find();
        return isGenerated ? "is generated, as its directory or its first comment says" : null;
    }

    public static Outcome refusal(BuildProblem problem) {
        return Outcome.refuse(problem.code(), problem.getMessage(), problem.file(), 0, 0, problem.suggestion());
    }

    @Override
    public void close() throws IOException {
        ProjectFiles.deleteRecursively(scratch);
        build.close();
    }
}
