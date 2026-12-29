package io.github.riktigrefactor.java.cli;

import io.github.riktigrefactor.java.Explanations;
import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refactoring;
import io.github.riktigrefactor.java.Refactorings;
import io.github.riktigrefactor.java.Refusal;
import io.github.riktigrefactor.java.Request;
import io.github.riktigrefactor.java.Tool;
import io.github.riktigrefactor.java.WarningCodes;
import io.github.riktigrefactor.java.Workspace;
import io.github.riktigrefactor.java.mcp.McpServer;
import io.github.riktigrefactor.java.protocol.Json;
import io.github.riktigrefactor.java.protocol.ProtocolResult.CommitMessage;
import io.github.riktigrefactor.java.protocol.UnifiedDiff;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The riktig-java command line: exit code 0 on success, 1 when the refactoring is refused, 2 on a usage or input error,
 * and 3 when {@code --commit} changed the files but made no commit.
 */
public final class Main {
    static final int SUCCESS = 0;
    static final int REFUSED = 1;
    static final int ERROR = 2;
    static final int NOT_COMMITTED = 3;

    private static final String USAGE = """
            Usage:
              riktig-java rename --experimental --workspace DIR --file FILE --at LINE:COLUMN --new-name NAME [--allow-dynamic-access] [--apply] [--commit] [--json] [--commit-message]
              riktig-java extract-iife --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java extract-method --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--apply] [--commit] [--json] [--commit-message]
              riktig-java move-static-member --experimental --workspace DIR --file FILE --at LINE:COLUMN --target QUALIFIED.NAME [--apply] [--commit] [--json] [--commit-message]
              riktig-java convert-to-instance-method --experimental --workspace DIR --file FILE --at LINE:COLUMN --receiver PARAMETER [--apply] [--commit] [--json] [--commit-message]
              riktig-java make-method-static --experimental --workspace DIR --file FILE --at LINE:COLUMN [--receiver-name NAME] [--apply] [--commit] [--json] [--commit-message]

              riktig-java extract-constant --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--also RANGE]... [--apply] [--commit] [--json] [--commit-message]
              riktig-java remove-unused-import --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java return-from-each-branch --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]

              riktig-java extract-variable --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--also RANGE]... [--apply] [--commit] [--json] [--commit-message]
              riktig-java inline-variable --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java remove-dead-assignment --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java introduce-guard-clause --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java unroll-loop --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java replace-parameter-with-value --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java replace-duplicate-method --experimental --workspace DIR --file FILE --at LINE:COLUMN --keep-at LINE:COLUMN [--keep-file FILE] [--apply] [--commit] [--json] [--commit-message]
              riktig-java inline-function --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]
              riktig-java extract-object-from-arguments --experimental --workspace DIR --file FILE --at LINE:COLUMN --parameters NAME,NAME --type-name NAME [--parameter-name NAME] [--apply] [--commit] [--json] [--commit-message]
              riktig-java change-comment --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-text TEXT [--apply] [--commit] [--json] [--commit-message]
              riktig-java remove-comment --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN [--apply] [--commit] [--json] [--commit-message]

              riktig-java explain-refusal CODE [--json]
              riktig-java mcp
              riktig-java skill
              riktig-java install
              riktig-java report-issue
              riktig-java doctor [--workspace DIR] [--json]

            The workspace is the directory of a Maven or Gradle build, or a build file in it.
            Opening a workspace runs its build, and so the code of its build scripts and plugins, also for a preview
            and for doctor. Use the tool only on code that you would build. The build runs in a copy of the project,
            outside the workspace, and its result is kept until something that it depends on changes. The tool says
            on stderr when it starts one, and stops it after 20 minutes, or RIKTIG_BUILD_MINUTES.
            The .java files of a directory without a build file are compiled together against the JDK alone.
            Lines and columns are 1-based; columns count Unicode scalar values. A range's end is exclusive.
            Every refactoring is experimental and needs --experimental.
            Every refactoring takes --selection-pattern REGEX, which checks the location, or gives it when --at or
            --range is left out: then its one group is the thing to act on. replace-duplicate-method also takes
            --keep-selection-pattern REGEX.
            --also LINE:COLUMN-LINE:COLUMN, or --also-selection-pattern REGEX, names one more occurrence in --file for
            extract-constant or extract-variable to replace; both may be repeated.
            --new-text - reads the new comment from stdin, as UTF-8.
            replace-duplicate-method deletes the method at --at and makes its calls use the method at --keep-at.
            By default the change is printed as a diff; --apply writes it, and --json prints the protocol result.
            --commit applies the change and commits only the edited files, with the message of --commit-message. It
            refuses when they, or other files that the workspace is built from, have uncommitted changes. When git makes
            no commit, the change stays applied and the exit code is 3.
            explain-refusal says more about a refusal or warning code, and what to do next.
            mcp runs a Model Context Protocol server on stdin and stdout.
            report-issue prints a draft issue body to fill in and file; it sends nothing.
            doctor reports whether the tool can refactor in the workspace, and what is missing; it changes nothing.

            AI agents: run `riktig-java skill` for instructions on using this tool.
            """;
    static final String TOOL_NAME = Tool.NAME;
    private static final String REPOSITORY = "RiktigRefactor/RiktigRefactor.Java";
    private static final Set<String> FLAGS_WITHOUT_VALUE = Set.of(
            "--apply",
            "--commit",
            "--json",
            "--commit-message",
            "--experimental",
            "--allow-dynamic-access",
            // Java has no caller information, so this option of the specification changes nothing.
            "--allow-caller-info-changes");
    private static final String ALSO = "--also";
    private static final String ALSO_SELECTION_PATTERN = "--also-selection-pattern";

    private Main() {}

    public static void main(String[] args) {
        if (args.length == 1 && "mcp".equals(args[0])) {
            serveMcp();
            return;
        }
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        return run(args, out, err, Doctor.Surroundings.real());
    }

    static int run(String[] args, PrintStream out, PrintStream err, Doctor.Surroundings surroundings) {
        if (args.length == 0 || "--help".equals(args[0]) || "help".equals(args[0])) {
            out.print(USAGE);
            return args.length == 0 ? ERROR : SUCCESS;
        }
        if (asksForHelp(args)) {
            String help = helpOf(args[0]);
            if (help != null) {
                out.print(help);
                return SUCCESS;
            }
        }
        if ("skill".equals(args[0]) && args.length == 1) {
            out.print(skillText());
            return SUCCESS;
        }
        if ("install".equals(args[0]) && args.length == 1) {
            out.print(InstallInstructions.from(skillText()));
            return SUCCESS;
        }
        if ("report-issue".equals(args[0]) && args.length == 1) {
            out.print(issueDraft(toolVersion(), osDescription(), runtimeDescription()));
            return SUCCESS;
        }
        if ("explain-refusal".equals(args[0])) {
            return explainRefusal(args, out, err);
        }
        try {
            return runCommand(args, out, err, surroundings);
        } catch (RuntimeException e) {
            e.printStackTrace(err);
            err.println(bugReportHint());
            return ERROR;
        }
    }

    /** Whether {@code --help} is given as an option, and not as the value of one. */
    private static boolean asksForHelp(String[] args) {
        for (int i = 1; i < args.length; i++) {
            boolean isAValue = args[i - 1].startsWith("--") && !FLAGS_WITHOUT_VALUE.contains(args[i - 1]);
            if ("--help".equals(args[i]) && !isAValue) {
                return true;
            }
        }
        return false;
    }

    /** What one command does and takes, or null when there is no such command. */
    private static String helpOf(String command) {
        String start = "  " + TOOL_NAME + " " + command;
        List<String> forms = USAGE.lines()
                .filter(line -> line.equals(start) || line.startsWith(start + " "))
                .toList();
        if (forms.isEmpty()) {
            return null;
        }
        Refactoring refactoring = Refactoring.named(command);
        return "Usage:\n" + String.join("\n", forms) + "\n\n"
                + (refactoring == null ? "" : refactoring.summary() + "\n\n")
                + "`" + TOOL_NAME + " --help` says what the options mean.\n";
    }

    /** JSON that a stream which can't encode every character still carries whole. */
    private static void printJson(PrintStream out, Object json) {
        CharsetEncoder encoder = out.charset().newEncoder();
        StringBuilder text = new StringBuilder();
        Json.write(json)
                .codePoints()
                .mapToObj(Character::toString)
                .forEach(character -> text.append(
                        encoder.canEncode(character)
                                ? character
                                : character
                                        .chars()
                                        .mapToObj(unit -> String.format("\\u%04x", unit))
                                        .collect(Collectors.joining())));
        out.println(text);
    }

    private static String bugReportHint() {
        return "This is a bug in " + TOOL_NAME + " " + toolVersion() + ". To report it, run: " + TOOL_NAME
                + " report-issue";
    }

    private static void serveMcp() {
        PrintStream protocol = System.out;
        // Anything else that prints, in the JDK or here, must not reach the client.
        System.setOut(System.err);
        try {
            new McpServer(toolVersion(), bugReportHint()).serve(System.in, protocol);
        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(ERROR);
        }
    }

    private static int explainRefusal(String[] args, PrintStream out, PrintStream err) {
        boolean json = args.length == 3 && "--json".equals(args[2]);
        if (args.length != 2 && !json) {
            return usageError("explain-refusal takes one code, and --json", err);
        }
        Map<String, Object> explanation = Explanations.of(args[1]);
        if (explanation == null) {
            err.println("Unknown code: " + args[1] + ". The codes are: " + String.join(", ", Explanations.codes()));
            return ERROR;
        }
        if (json) {
            printJson(out, explanation);
        } else {
            out.println(explanation.get("code") + ": " + explanation.get("meaning"));
            out.println("Next steps:");
            ((List<?>) explanation.get("nextSteps")).forEach(step -> out.println("- " + step));
        }
        return SUCCESS;
    }

    private static int runCommand(String[] args, PrintStream out, PrintStream err, Doctor.Surroundings surroundings) {
        Refactoring refactoring = Refactoring.named(args[0]);
        if (refactoring == null && !"doctor".equals(args[0])) {
            return usageError("Unknown command: " + args[0], err);
        }
        if ("doctor".equals(args[0]) && !Set.of("--workspace", "--json").containsAll(flagNames(args))) {
            return usageError("doctor takes only --workspace and --json", err);
        }
        Set<String> allowed = refactoring == null ? Set.of("--workspace", "--json") : flagsOf(refactoring);
        Map<String, String> flags = new HashMap<>();
        // These may be repeated, so each is kept.
        List<Map.Entry<String, String>> also = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            if (!allowed.contains(args[i])) {
                return usageError(
                        (args[i].startsWith("--") ? "Unknown option of " + args[0] + ": " : "Unexpected argument: ")
                                + args[i],
                        err);
            }
            if (FLAGS_WITHOUT_VALUE.contains(args[i])) {
                flags.put(args[i], "true");
            } else if (i + 1 < args.length) {
                if (ALSO.equals(args[i]) || ALSO_SELECTION_PATTERN.equals(args[i])) {
                    also.add(Map.entry(args[i], args[++i]));
                } else {
                    flags.put(args[i], args[++i]);
                }
            } else {
                return usageError("Missing the value of " + args[i], err);
            }
        }
        if (refactoring == null) {
            return Doctor.run(flags.get("--workspace"), flags.containsKey("--json"), surroundings, out, err);
        }
        try {
            return refactor(refactoring, flags, also, out, err);
        } catch (UsageException | InputException e) {
            err.println(e.getMessage());
            return ERROR;
        } catch (IOException e) {
            err.println("Error: " + e.getMessage());
            return ERROR;
        }
    }

    private static List<String> flagNames(String[] args) {
        return Stream.of(args).filter(arg -> arg.startsWith("--")).toList();
    }

    private static int usageError(String message, PrintStream err) {
        err.println(message);
        err.print(USAGE);
        return ERROR;
    }

    private static String skillText() {
        try (var skill = Main.class.getResourceAsStream("/SKILL.md")) {
            return new String(skill.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final Map<String, String> OPTION_FLAGS = Map.ofEntries(
            Map.entry("--new-name", "newName"),
            Map.entry("--new-text", "newText"),
            Map.entry("--receiver-name", "receiverName"),
            Map.entry("--receiver", "receiver"),
            Map.entry("--target", "target"),
            Map.entry("--parameters", "parameters"),
            Map.entry("--type-name", "typeName"),
            Map.entry("--parameter-name", "parameterName"),
            Map.entry("--experimental", "experimental"),
            Map.entry("--allow-dynamic-access", "allowDynamicAccess"),
            Map.entry("--allow-caller-info-changes", "allowCallerInfoChanges"));

    private static final Set<String> COMMON_FLAGS = Set.of(
            "--workspace",
            "--file",
            "--selection-pattern",
            "--apply",
            "--commit",
            "--json",
            "--commit-message",
            "--experimental");

    /** Writes the request that the flags spell, has the library carry it out, and shows the result. */
    private static int refactor(
            Refactoring refactoring,
            Map<String, String> flags,
            List<Map.Entry<String, String>> also,
            PrintStream out,
            PrintStream err)
            throws IOException, UsageException, InputException {
        Request request = request(refactoring, flags, also);
        Refactorings.Result result;
        boolean withCommitMessage = flags.containsKey("--commit-message") || flags.containsKey("--commit");
        try {
            result = Refactorings.run(request, "--experimental", withCommitMessage, err::println);
        } catch (InputException e) {
            if (e.missing() != null) {
                throw new UsageException("Missing " + flagFor(refactoring, e.missing()) + "\n" + USAGE);
            }
            throw e;
        }
        // Before anything is shown: a result that could not be written is not one to report.
        if (flags.containsKey("--commit")) {
            result = result.applyAndCommit();
        } else if (flags.containsKey("--apply")) {
            result.apply();
        }
        boolean json = flags.containsKey("--json");
        if (json) {
            printJson(out, result.toProtocol(withCommitMessage));
        }
        if (result.outcome() instanceof Outcome.Refused refused) {
            if (!json) {
                print(out, refused.reason());
            }
            return REFUSED;
        }
        Outcome.Success success = (Outcome.Success) result.outcome();
        if (!json) {
            out.print(UnifiedDiff.of(result.workspace().sources(), success.edits()));
            success.warnings().forEach(w -> out.println("Warning (" + w.code() + "): " + w.message()));
            if (withCommitMessage) {
                CommitMessage commit = result.commitMessage();
                out.println(commit.subject() + "\n\n" + commit.body() + "\n\n" + commit.trailer());
            }
        }
        boolean notCommitted = success.warnings().stream().anyMatch(w -> WarningCodes.COMMIT_FAILED.equals(w.code()));
        return notCommitted ? NOT_COMMITTED : SUCCESS;
    }

    private static Set<String> flagsOf(Refactoring refactoring) {
        Set<String> flags = new HashSet<>(COMMON_FLAGS);
        flags.add(refactoring.locationKind() == Refactoring.LocationKind.CURSOR ? "--at" : "--range");
        OPTION_FLAGS.forEach((flag, option) -> {
            if (refactoring.options().stream().anyMatch(o -> o.name().equals(option))) {
                flags.add(flag);
            }
        });
        if (refactoring == Refactoring.REPLACE_DUPLICATE_METHOD) {
            flags.addAll(Set.of(
                    "--keep-at", "--keep-file", "--keep-selection-pattern", "--duplicate-at", "--duplicate-file"));
        }
        if (refactoring.options().stream().anyMatch(o -> Refactoring.ADDITIONAL_OCCURRENCES.equals(o.name()))) {
            flags.addAll(Set.of(ALSO, ALSO_SELECTION_PATTERN));
        }
        return flags;
    }

    private static String flagFor(Refactoring refactoring, String part) {
        return switch (part) {
            case "start" -> refactoring.locationKind() == Refactoring.LocationKind.CURSOR ? "--at" : "--range";
            case "end" -> "--range";
            case "workspace", "file" -> "--" + part;
            case "keep" -> "--keep-at";
            default ->
                OPTION_FLAGS.entrySet().stream()
                        .filter(entry -> entry.getValue().equals(part))
                        .map(Map.Entry::getKey)
                        .findFirst()
                        .orElse(part);
        };
    }

    private static Request request(
            Refactoring refactoring, Map<String, String> flags, List<Map.Entry<String, String>> also)
            throws UsageException, IOException {
        Map<String, Object> options = new HashMap<>();
        for (var entry : OPTION_FLAGS.entrySet()) {
            String value = flags.get(entry.getKey());
            if (value != null) {
                options.put(
                        entry.getValue(),
                        switch (entry.getValue()) {
                            case "experimental", "allowDynamicAccess", "allowCallerInfoChanges" -> true;
                            case "parameters" -> List.of(value.split(","));
                            case "newText" -> "-".equals(value) ? textFromStdin() : value;
                            default -> value;
                        });
            }
        }
        String file = fromCurrentDirectory(flags.get("--workspace"), flags.get("--file"));
        String at = flags.get(refactoring.locationKind() == Refactoring.LocationKind.CURSOR ? "--at" : "--range");
        Request.Location location = location(refactoring, file, at, flags.get("--selection-pattern"));
        if (!also.isEmpty()) {
            List<Request.Location> occurrences = new ArrayList<>();
            for (var flag : also) {
                occurrences.add(
                        ALSO.equals(flag.getKey())
                                ? location(refactoring, null, flag.getValue(), null)
                                : location(refactoring, null, null, flag.getValue()));
            }
            options.put(Refactoring.ADDITIONAL_OCCURRENCES, occurrences);
        }
        if (refactoring == Refactoring.REPLACE_DUPLICATE_METHOD) {
            return replaceDuplicateRequest(refactoring, flags, location, options);
        }
        return new Request(refactoring.commandName(), flags.get("--workspace"), location, options);
    }

    private static String textFromStdin() throws IOException, UsageException {
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(ByteBuffer.wrap(System.in.readAllBytes()))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new UsageException("The text on stdin is not UTF-8");
        }
    }

    /**
     * The location is the duplicate, which is deleted, and {@code keep} the method that stays. With the older
     * {@code --duplicate-at}, {@code --at} is the method that stays.
     */
    private static Request replaceDuplicateRequest(
            Refactoring refactoring, Map<String, String> flags, Request.Location location, Map<String, Object> options)
            throws UsageException {
        boolean oldForm = flags.containsKey("--duplicate-at") || flags.containsKey("--duplicate-file");
        boolean givesKeep = flags.containsKey("--keep-at")
                || flags.containsKey("--keep-file")
                || flags.containsKey("--keep-selection-pattern");
        if (oldForm && givesKeep) {
            throw new UsageException(
                    "Give the method to keep with --keep-at, or the duplicate with --duplicate-at, not both");
        }
        String workspace = flags.get("--workspace");
        if (oldForm) {
            String duplicateFile = flags.containsKey("--duplicate-file")
                    ? fromCurrentDirectory(workspace, flags.get("--duplicate-file"))
                    : location.file();
            Request.Location duplicate = location(refactoring, duplicateFile, flags.get("--duplicate-at"), null);
            options.put("keep", location);
            return new Request(refactoring.commandName(), workspace, duplicate, options);
        }
        if (givesKeep) {
            String keepFile = fromCurrentDirectory(workspace, flags.get("--keep-file"));
            options.put(
                    "keep",
                    location(refactoring, keepFile, flags.get("--keep-at"), flags.get("--keep-selection-pattern")));
        }
        return new Request(refactoring.commandName(), workspace, location, options);
    }

    /** A file that is not in the workspace by its relative name may be named from the current directory. */
    private static String fromCurrentDirectory(String workspace, String file) {
        if (workspace == null || file == null) {
            return file;
        }
        try {
            Path path = Path.of(file);
            if (!path.isAbsolute()
                    && !Files.exists(Workspace.rootOf(Path.of(workspace)).resolve(path))
                    && Files.exists(path)) {
                return path.toAbsolutePath().normalize().toString();
            }
        } catch (InvalidPathException e) {
            // The library reports it.
        }
        return file;
    }

    private static Request.Location location(Refactoring refactoring, String file, String at, String pattern)
            throws UsageException {
        if (at == null) {
            return new Request.Location(file, null, null, pattern);
        }
        if (refactoring.locationKind() == Refactoring.LocationKind.CURSOR) {
            return new Request.Location(file, position(at), null, pattern);
        }
        String[] range = at.split("-", 2);
        if (range.length != 2) {
            throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
        }
        return new Request.Location(file, position(range[0]), position(range[1]), pattern);
    }

    private static Request.Position position(String lineColumn) throws UsageException {
        String[] parts = lineColumn.split(":");
        try {
            if (parts.length == 2) {
                return new Request.Position(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new UsageException("Not a position in a file: " + lineColumn + " (expected LINE:COLUMN)");
    }

    private static void print(PrintStream out, Refusal reason) {
        out.println("Refused (" + reason.code() + "): " + reason.message());
        if (reason.suggestion() != null) {
            out.println("Suggestion: " + reason.suggestion());
        }
    }

    static String issueDraft(String version, String operatingSystem, String runtime) {
        return """
                <!--
                Report a problem with %1$s %2$s at
                https://github.com/%5$s/issues/new/choose
                or file this text with:
                gh issue create --repo %5$s --title "<one-line summary>" --body-file <this file>

                Before filing:
                - Cut the case down to a small standalone program that still shows the problem.
                - Leave out code you may not share.
                - AI agents: show the person the complete issue text, and file it only with their approval.
                -->

                ### What kind of problem

                <!-- Behavior change or wrong output, wrong or unhelpful refusal, or crash. -->

                ### Tool and environment

                %1$s %2$s
                %3$s
                %4$s

                ### Command or request

                ### Minimal input

                ### What happened

                ### What you expected
                """.formatted(TOOL_NAME, version, operatingSystem, runtime, REPOSITORY);
    }

    static String toolVersion() {
        return Tool.version();
    }

    static String osDescription() {
        return System.getProperty("os.name") + " " + System.getProperty("os.version");
    }

    static String runtimeDescription() {
        return "Java " + System.getProperty("java.version");
    }

    private static String required(Map<String, String> options, String name) throws UsageException {
        String value = options.get(name);
        if (value == null) {
            throw new UsageException("Missing " + name + "\n" + USAGE);
        }
        return value;
    }

    static final class UsageException extends Exception {
        private static final long serialVersionUID = 1L;

        UsageException(String message) {
            super(message);
        }
    }
}
