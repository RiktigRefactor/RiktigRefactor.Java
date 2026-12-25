package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.analysis.CompilerSettings;
import io.github.riktigrefactor.java.analysis.Program;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.build.BuildProblem;
import io.github.riktigrefactor.java.build.BuiltWorkspace;
import io.github.riktigrefactor.java.build.EnclosingProject;
import io.github.riktigrefactor.java.commit.CommitMessages;
import io.github.riktigrefactor.java.commit.GitCommit;
import io.github.riktigrefactor.java.protocol.ProtocolResult;
import io.github.riktigrefactor.java.protocol.ProtocolResult.CommitMessage;
import io.github.riktigrefactor.java.protocol.SourceText;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The entry point of the library: it carries out one request. The command line and the MCP server only write requests
 * and show results, so what is checked here, such as the opt-in for an experimental refactoring, holds for both.
 */
public final class Refactorings {
    private Refactorings() {}

    /** What a request led to. */
    public static final class Result {
        private final Workspace workspace;
        private final Outcome outcome;
        private final CommitMessage commitMessage;

        /** Whether a Maven or Gradle build compiles the workspace. */
        private final boolean isBuilt;

        private Result(Workspace workspace, Outcome outcome, CommitMessage commitMessage) {
            this(workspace, outcome, commitMessage, false);
        }

        private Result(Workspace workspace, Outcome outcome, CommitMessage commitMessage, boolean isBuilt) {
            this.isBuilt = isBuilt;
            this.workspace = workspace;
            this.outcome = outcome;
            this.commitMessage = commitMessage;
        }

        /** The workspace as it was read, without any sources when the request was refused before reading it. */
        public Workspace workspace() {
            return workspace;
        }

        public Outcome outcome() {
            return outcome;
        }

        /** The suggested commit message of a success, or null when the request was run without one. */
        public CommitMessage commitMessage() {
            return commitMessage;
        }

        /** The protocol's result document; a success has its {@code commit} only when that is asked for. */
        public Map<String, Object> toProtocol(boolean withCommitMessage) {
            CommitMessage commit = withCommitMessage && outcome instanceof Outcome.Success ? commitMessage() : null;
            return ProtocolResult.of(workspace, outcome, commit);
        }

        /**
         * Writes the files that a success changes; a refusal writes nothing. Every file is checked before the first
         * one is written, and nothing is written when a check fails (the specification's "Writing files").
         */
        public void apply() throws IOException, InputException {
            if (!(outcome instanceof Outcome.Success success)) {
                return;
            }
            Map<Path, String> changed = new LinkedHashMap<>();
            for (var entry :
                    TextEdit.apply(workspace.sources(), success.edits()).entrySet()) {
                String read = workspace.sources().get(entry.getKey());
                if (!entry.getValue().equals(read)) {
                    Path file = workspace.root().resolve(entry.getKey());
                    checkThatItMayBeWritten(file, read);
                    changed.put(file, entry.getValue());
                }
            }
            for (var entry : changed.entrySet()) {
                Files.writeString(entry.getKey(), entry.getValue(), StandardCharsets.UTF_8);
            }
        }

        /**
         * {@link #apply()}, and then commits the files that changed, and only those, with the commit message, which the
         * request has to be run with. Returns a refusal, with nothing written, when the commit could hold more or less
         * than the change; and the success with the warning {@code commit-failed} when the files are written but git
         * did not commit them.
         */
        public Result applyAndCommit() throws IOException, InputException {
            if (!(outcome instanceof Outcome.Success success)) {
                return this;
            }
            Objects.requireNonNull(commitMessage, "run the request with a commit message");
            Set<String> edited = TextEdit.apply(workspace.sources(), success.edits()).entrySet().stream()
                    .filter(entry ->
                            !entry.getValue().equals(workspace.sources().get(entry.getKey())))
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toCollection(TreeSet::new));
            Refusal refusal = GitCommit.refusalBeforeApplying(
                    workspace.root(), edited, isBuilt, OtherFiles::isReadForARefactoring);
            if (refusal != null) {
                return new Result(workspace, new Outcome.Refused(refusal), null, isBuilt);
            }
            apply();
            String failure = GitCommit.commit(workspace.root(), edited, commitMessage);
            if (failure == null) {
                return this;
            }
            List<Warning> warnings = new ArrayList<>(success.warnings());
            warnings.add(new Warning(
                    WarningCodes.COMMIT_FAILED,
                    "The change is applied, but git did not commit it:\n" + failure,
                    null,
                    0,
                    0));
            return new Result(workspace, new Outcome.Success(success.edits(), warnings), commitMessage, isBuilt);
        }

        private void checkThatItMayBeWritten(Path file, String read) throws IOException, InputException {
            if (Files.notExists(file)) {
                throw nothingWritten(file, "was deleted after it was read");
            }
            // Resolves symbolic links and Windows junctions, those of the workspace itself too.
            if (!file.toRealPath().startsWith(workspace.root().toRealPath())) {
                throw nothingWritten(file, "goes through a link to a file outside the workspace");
            }
            if (!Files.isWritable(file)) {
                throw nothingWritten(file, "cannot be written");
            }
            if (!Files.readString(file, StandardCharsets.UTF_8).equals(read)) {
                throw nothingWritten(file, "changed after it was read");
            }
        }

        private static InputException nothingWritten(Path file, String problem) {
            return new InputException("Nothing was written: " + file + " " + problem);
        }
    }

    /** Carries out a request. Nothing is written until {@link Result#apply()}. */
    public static Result run(Request request) throws IOException, InputException {
        return run(request, "\"experimental\": true in options", true, message -> {});
    }

    /**
     * Carries out a request for an interface that spells the opt-in in its own way, such as {@code --experimental}.
     *
     * @param withCommitMessage whether to work out the commit message, which can mean running the refactoring again
     * @param progress is told what takes long, such as a build, when it starts
     */
    public static Result run(
            Request request, String experimentalAsSpelled, boolean withCommitMessage, Consumer<String> progress)
            throws IOException, InputException {
        Refactoring refactoring = Refactoring.named(request.refactoring());
        if (refactoring == null) {
            throw new InputException("Unknown refactoring: " + request.refactoring());
        }
        Path workspacePath = workspacePath(request.workspace());

        // Before anything is read: without the opt-in, nothing about the workspace matters.
        Outcome notOptedIn = Experimental.refusalUnlessOptedIn(
                refactoring.commandName(),
                Boolean.TRUE.equals(request.options().get(Refactoring.EXPERIMENTAL)),
                experimentalAsSpelled);
        if (notOptedIn != null) {
            return new Result(
                    new Workspace(Workspace.rootOf(workspacePath), Map.of(), List.of(), Map.of()), notOptedIn, null);
        }

        checkOptions(refactoring, request.options());
        if (!Files.exists(workspacePath)) {
            throw new InputException("The workspace " + request.workspace() + " does not exist");
        }
        Workspace workspace = Workspace.load(workspacePath);

        Request.Location location = request.location();
        if (location == null || location.file() == null) {
            throw InputException.missing("file");
        }
        String file = sourceFile(workspace, location.file());
        boolean cursor = refactoring.locationKind() == Refactoring.LocationKind.CURSOR;
        SelectionPatterns.Result place = resolve(workspace, file, location, cursor);
        if (place.refused() != null) {
            return new Result(workspace, place.refused(), null);
        }

        // With the files of further locations relative to the workspace, so that the commit trailer can be replayed.
        Map<String, Object> replayableOptions = new LinkedHashMap<>(request.options());
        String keepFile = null;
        SelectionPatterns.Result keep = new SelectionPatterns.Result(-1, -1, null);
        if (request.options().get("keep") instanceof Request.Location kept) {
            keepFile = kept.file() == null ? file : sourceFile(workspace, kept.file());
            replayableOptions.put("keep", inFile(kept, keepFile));
            keep = resolve(workspace, keepFile, kept, true);
            if (keep.refused() != null) {
                return new Result(workspace, keep.refused(), null);
            }
        }

        List<Place> additionalOccurrences = new ArrayList<>();
        if (request.options().get(Refactoring.ADDITIONAL_OCCURRENCES) instanceof List<?> locations) {
            List<Request.Location> replayable = new ArrayList<>();
            for (Object occurrence : locations) {
                Request.Location other = (Request.Location) occurrence;
                String otherFile = other.file() == null ? file : sourceFile(workspace, other.file());
                SelectionPatterns.Result found = resolve(workspace, otherFile, other, false);
                if (found.refused() != null) {
                    return new Result(workspace, found.refused(), null);
                }
                additionalOccurrences.add(new Place(otherFile, found.start(), found.end()));
                replayable.add(inFile(other, otherFile));
            }
            replayableOptions.put(Refactoring.ADDITIONAL_OCCURRENCES, replayable);
        }

        Places places = new Places(file, place, keepFile, keep.start(), additionalOccurrences, replayableOptions);
        var packagesOutside = new PackagesOutsideWorkspace(workspace.root());
        try (BuiltWorkspace built =
                BuiltWorkspace.open(workspacePath, workspace.root(), workspace.sources(), progress)) {
            if (built == null) {
                Program program = Program.of(workspace.sources(), CompilerSettings.JDK_ALONE)
                        .withPackagesAlsoOutside(packagesOutside);
                Outcome outcome = namingTheDirectoryAround(
                        workspace, outcome(workspace, program, refactoring, places, request.options(), null));
                CommitMessage commitMessage = withCommitMessage
                        ? commitMessage(workspace, program, refactoring, places, outcome, null)
                        : null;
                return new Result(workspace, outcome, commitMessage);
            }
            Workspace withBuilt = workspace.withBuilt(built.otherSources());
            Set<String> files = new HashSet<>(places.files());
            while (true) {
                Program program = built.programFor(files).withPackagesAlsoOutside(packagesOutside);
                Workspace seen = withBuilt.withOtherFiles(built.filesOutsideTheProgram());
                Outcome outcome = outcome(seen, program, refactoring, places, request.options(), built);
                Set<String> missing =
                        outcome instanceof Outcome.Success success ? built.filesWhoseUsesAreMissing(success) : Set.of();
                if (!files.addAll(missing)) {
                    CommitMessage commitMessage = withCommitMessage
                            ? commitMessage(seen, program, refactoring, places, outcome, built)
                            : null;
                    return new Result(withBuilt, outcome, commitMessage, true);
                }
            }
        } catch (BuildProblem problem) {
            return new Result(workspace, BuiltWorkspace.refusal(problem), null);
        }
    }

    /**
     * The places in the workspace that a request names.
     *
     * @param replayableOptions the request's options, with their files relative to the workspace, for the commit trailer
     */
    private record Places(
            String file,
            SelectionPatterns.Result place,
            String keepFile,
            int keepStart,
            List<Place> additionalOccurrences,
            Map<String, Object> replayableOptions) {
        Set<String> files() {
            Set<String> files = new HashSet<>(Set.of(file));
            if (keepFile != null) {
                files.add(keepFile);
            }
            additionalOccurrences.forEach(occurrence -> files.add(occurrence.file()));
            return files;
        }
    }

    /** A plain directory may not compile for want of what the build around it gives. */
    private static Outcome namingTheDirectoryAround(Workspace workspace, Outcome outcome) throws IOException {
        if (outcome instanceof Outcome.Refused refused
                && RefusalCodes.INPUT_HAS_ERRORS.equals(refused.reason().code())) {
            Path project = EnclosingProject.around(workspace.root().toRealPath());
            if (project != null) {
                Refusal reason = refused.reason();
                return Outcome.refuse(
                        reason.code(),
                        reason.message(),
                        reason.file(),
                        reason.start(),
                        reason.end(),
                        "If the code is part of the project in " + project + ", use that directory as the workspace.");
            }
        }
        return outcome;
    }

    /** Checks a success against the build, which a plain directory does not have. */
    private static Outcome check(BuiltWorkspace built, Outcome.Success success) throws IOException {
        return built == null ? success : built.check(success);
    }

    /**
     * @param seen the workspace, with every file that may name what is in the program as one of its other files
     */
    private static Outcome outcome(
            Workspace seen,
            Program program,
            Refactoring refactoring,
            Places places,
            Map<String, Object> options,
            BuiltWorkspace built)
            throws IOException {
        Outcome outcome = refactoring.run(
                program,
                places.file(),
                places.place().start(),
                places.place().end(),
                options,
                places.keepFile(),
                places.keepStart(),
                places.additionalOccurrences());
        if (built != null && outcome instanceof Outcome.Success success) {
            outcome = built.checkThatFilesMayBeEdited(success);
        }
        outcome = OtherFiles.check(
                seen,
                program,
                built == null ? Map.of() : built.uncompiledFiles(),
                outcome,
                refactoring,
                Boolean.TRUE.equals(options.get("allowDynamicAccess")));
        if (outcome instanceof Outcome.Success success) {
            outcome = HardLinks.check(seen.root(), success);
        }
        if (outcome instanceof Outcome.Success success) {
            outcome = check(built, success);
        }
        return outcome;
    }

    /** The commit message of a success, or null for a refusal. */
    private static CommitMessage commitMessage(
            Workspace seen,
            Program program,
            Refactoring refactoring,
            Places places,
            Outcome outcome,
            BuiltWorkspace built)
            throws IOException {
        if (!(outcome instanceof Outcome.Success success)) {
            return null;
        }
        var target = new CommitMessages.Target(
                refactoring,
                program,
                places.file(),
                places.place().start(),
                places.place().end(),
                places.replayableOptions(),
                places.keepFile(),
                places.keepStart());
        // The same program and checks as the success, so that only the options differ.
        return CommitMessages.of(
                target, success, options -> outcome(seen, program, refactoring, places, options, built));
    }

    /** The location with its file, when it gives one, named as the workspace names it. */
    private static Request.Location inFile(Request.Location location, String file) {
        return new Request.Location(
                location.file() == null ? null : file, location.start(), location.end(), location.selectionPattern());
    }

    private static Path workspacePath(String workspace) throws InputException {
        if (workspace == null) {
            throw InputException.missing("workspace");
        }
        try {
            return Path.of(workspace);
        } catch (InvalidPathException e) {
            throw new InputException("Not a path: " + workspace);
        }
    }

    private static void checkOptions(Refactoring refactoring, Map<String, Object> options) throws InputException {
        for (String name : options.keySet()) {
            if (refactoring.options().stream().noneMatch(option -> option.name().equals(name))) {
                throw new InputException(refactoring.commandName() + " does not take the option " + name);
            }
        }
        for (Refactoring.Option option : refactoring.options()) {
            Object value = options.get(option.name());
            if (value == null) {
                if (option.required()) {
                    throw InputException.missing(option.name());
                }
                continue;
            }
            boolean fits = switch (option.type()) {
                case TEXT -> value instanceof String;
                case FLAG -> value instanceof Boolean;
                case NAMES -> value instanceof List<?> list && list.stream().allMatch(String.class::isInstance);
                case LOCATION -> value instanceof Request.Location;
                case LOCATIONS ->
                    value instanceof List<?> list && list.stream().allMatch(Request.Location.class::isInstance);
            };
            if (!fits) {
                throw new InputException("The option " + option.name() + " has a value of the wrong type");
            }
        }
    }

    /** The workspace-relative name of a file that is given relative to the workspace's root, or absolutely. */
    private static String sourceFile(Workspace workspace, String given) throws InputException {
        String file = given.replace('\\', '/');
        if (!workspace.sources().containsKey(file)) {
            try {
                Path path = workspace.root().resolve(given).normalize();
                if (path.startsWith(workspace.root())) {
                    file = workspace.root().relativize(path).toString().replace('\\', '/');
                }
            } catch (InvalidPathException e) {
                throw new InputException("Not a path: " + given);
            }
        }
        if (!workspace.sources().containsKey(file)) {
            throw new InputException("The file " + given + " is not a .java file in the workspace " + workspace.root());
        }
        return file;
    }

    private static SelectionPatterns.Result resolve(
            Workspace workspace, String file, Request.Location location, boolean cursor) throws InputException {
        String text = workspace.sources().get(file);
        if (location.start() == null) {
            if (location.end() != null) {
                throw InputException.missing("start");
            }
            if (location.selectionPattern() == null) {
                throw InputException.missing("start");
            }
            return SelectionPatterns.locate(location.selectionPattern(), file, text, cursor);
        }
        int start = offset(text, location.start());
        int end = location.end() == null ? start : offset(text, location.end());
        if (cursor) {
            if (end != start) {
                throw new InputException("The location is a cursor, so its end is its start");
            }
        } else if (location.end() == null) {
            throw InputException.missing("end");
        }
        if (location.selectionPattern() == null) {
            return new SelectionPatterns.Result(start, end, null);
        }
        return SelectionPatterns.check(location.selectionPattern(), file, text, start, end, cursor);
    }

    private static int offset(String text, Request.Position position) throws InputException {
        int offset = position.line() < 1 || position.column() < 1
                ? -1
                : SourceText.offset(text, position.line(), position.column());
        if (offset < 0) {
            throw new InputException("Not a position in the file: " + position.line() + ":" + position.column());
        }
        return offset;
    }
}
