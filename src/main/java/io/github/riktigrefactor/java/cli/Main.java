package io.github.riktigrefactor.java.cli;

import io.github.riktigrefactor.java.Experimental;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refusal;
import io.github.riktigrefactor.java.Workspace;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.converttoinstance.ConvertToInstanceMethod;
import io.github.riktigrefactor.java.extractconstant.ExtractConstant;
import io.github.riktigrefactor.java.extractiife.ExtractIife;
import io.github.riktigrefactor.java.extractmethod.ExtractMethod;
import io.github.riktigrefactor.java.extractobject.ExtractObjectFromArguments;
import io.github.riktigrefactor.java.extractvariable.ExtractVariable;
import io.github.riktigrefactor.java.inlinefunction.InlineFunction;
import io.github.riktigrefactor.java.inlinevariable.InlineVariable;
import io.github.riktigrefactor.java.introduceguardclause.IntroduceGuardClause;
import io.github.riktigrefactor.java.makestatic.MakeMethodStatic;
import io.github.riktigrefactor.java.movestatic.MoveStaticMember;
import io.github.riktigrefactor.java.protocol.Json;
import io.github.riktigrefactor.java.protocol.ProtocolResult;
import io.github.riktigrefactor.java.protocol.ProtocolResult.CommitMessage;
import io.github.riktigrefactor.java.protocol.SourceText;
import io.github.riktigrefactor.java.protocol.UnifiedDiff;
import io.github.riktigrefactor.java.removedeadassignment.RemoveDeadAssignment;
import io.github.riktigrefactor.java.removeunusedimport.RemoveUnusedImport;
import io.github.riktigrefactor.java.rename.Rename;
import io.github.riktigrefactor.java.replaceduplicate.ReplaceDuplicateMethod;
import io.github.riktigrefactor.java.replaceparameter.ReplaceParameterWithValue;
import io.github.riktigrefactor.java.returnfromeachbranch.ReturnFromEachBranch;
import io.github.riktigrefactor.java.unrollloop.UnrollLoop;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The riktig-java command line: exit code 0 on success, 1 when the refactoring is refused, 2 on a usage or input error. */
public final class Main {
    static final int SUCCESS = 0;
    static final int REFUSED = 1;
    static final int ERROR = 2;

    private static final String USAGE = """
            Usage:
              riktig-java rename --experimental --workspace DIR --file FILE --at LINE:COLUMN --new-name NAME [--allow-dynamic-access] [--apply] [--json] [--commit-message]
              riktig-java extract-iife --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java extract-method --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--apply] [--json] [--commit-message]
              riktig-java move-static-member --experimental --workspace DIR --file FILE --at LINE:COLUMN --target QUALIFIED.NAME [--apply] [--json] [--commit-message]
              riktig-java convert-to-instance-method --experimental --workspace DIR --file FILE --at LINE:COLUMN --receiver PARAMETER [--apply] [--json] [--commit-message]
              riktig-java make-method-static --experimental --workspace DIR --file FILE --at LINE:COLUMN [--receiver-name NAME] [--apply] [--json] [--commit-message]

              riktig-java extract-constant --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--apply] [--json] [--commit-message]
              riktig-java remove-unused-import --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java return-from-each-branch --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]

              riktig-java extract-variable --experimental --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--apply] [--json] [--commit-message]
              riktig-java inline-variable --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java remove-dead-assignment --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java introduce-guard-clause --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java unroll-loop --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java replace-parameter-with-value --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java replace-duplicate-method --experimental --workspace DIR --file FILE --at LINE:COLUMN --keep-at LINE:COLUMN [--keep-file FILE] [--apply] [--json] [--commit-message]
              riktig-java inline-function --experimental --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java extract-object-from-arguments --experimental --workspace DIR --file FILE --at LINE:COLUMN --parameters NAME,NAME --type-name NAME --parameter-name NAME [--apply] [--json] [--commit-message]

              riktig-java skill
              riktig-java install
              riktig-java report-issue
              riktig-java doctor [--workspace DIR] [--json]

            The workspace is a directory (or a build file in it) whose .java files are compiled together.
            Lines and columns are 1-based; columns count Unicode scalar values. A range's end is exclusive.
            Every refactoring is experimental and needs --experimental.
            replace-duplicate-method deletes the method at --at and makes its calls use the method at --keep-at.
            By default the change is printed as a diff; --apply writes it, and --json prints the protocol result.
            report-issue prints a draft issue body to fill in and file; it sends nothing.
            doctor reports whether the tool can refactor in the workspace, and what is missing; it changes nothing.

            AI agents: run `riktig-java skill` for instructions on using this tool.
            """;
    static final String TOOL_NAME = "riktig-java";
    private static final String REPOSITORY = "RiktigRefactor/RiktigRefactor.Java";
    private static final Set<String> FLAGS = Set.of(
            "--apply",
            "--json",
            "--commit-message",
            "--experimental",
            "--allow-dynamic-access",
            // Java has no caller information, so this option of the specification changes nothing.
            "--allow-caller-info-changes");

    private static final Set<String> REFACTORINGS = Set.of(
            "rename",
            "extract-iife",
            "extract-method",
            "move-static-member",
            "convert-to-instance-method",
            "make-method-static",
            "extract-constant",
            "remove-unused-import",
            "return-from-each-branch",
            "extract-variable",
            "inline-variable",
            "remove-dead-assignment",
            "introduce-guard-clause",
            "unroll-loop",
            "replace-parameter-with-value",
            "replace-duplicate-method",
            "inline-function",
            "extract-object-from-arguments");

    private Main() {}

    public static void main(String[] args) {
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
        try {
            return runCommand(args, out, err, surroundings);
        } catch (RuntimeException e) {
            e.printStackTrace(err);
            err.println("This is a bug in " + TOOL_NAME + " " + toolVersion() + ". To report it, run: " + TOOL_NAME
                    + " report-issue");
            return ERROR;
        }
    }

    private static int runCommand(String[] args, PrintStream out, PrintStream err, Doctor.Surroundings surroundings) {
        Map<String, String> options = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            if (FLAGS.contains(args[i])) {
                options.put(args[i], "true");
            } else if (args[i].startsWith("--") && i + 1 < args.length) {
                options.put(args[i], args[++i]);
            } else {
                err.println("Unexpected argument: " + args[i]);
                err.print(USAGE);
                return ERROR;
            }
        }
        if ("doctor".equals(args[0])) {
            if (!Set.of("--workspace", "--json").containsAll(options.keySet())) {
                err.println("doctor takes only --workspace and --json");
                err.print(USAGE);
                return ERROR;
            }
            return Doctor.run(options.get("--workspace"), options.containsKey("--json"), surroundings, out);
        }
        try {
            return run(args[0], options, out);
        } catch (UsageException e) {
            err.println(e.getMessage());
            return ERROR;
        } catch (IOException e) {
            err.println("Error: " + e.getMessage());
            return ERROR;
        }
    }

    private static String skillText() {
        try (var skill = Main.class.getResourceAsStream("/SKILL.md")) {
            return new String(skill.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int run(String command, Map<String, String> options, PrintStream out)
            throws IOException, UsageException {
        if (!REFACTORINGS.contains(command)) {
            throw new UsageException("Unknown command: " + command + "\n" + USAGE);
        }
        Outcome notOptedIn =
                Experimental.refusalUnlessOptedIn(command, options.containsKey("--experimental"), "--experimental");
        if (notOptedIn instanceof Outcome.Refused refused) {
            Path root = Workspace.rootOf(Path.of(required(options, "--workspace")));
            if (options.containsKey("--json")) {
                out.println(Json.write(ProtocolResult.refusedBeforeLoading(root, refused.reason())));
            } else {
                print(out, refused.reason());
            }
            return REFUSED;
        }
        acceptOtherSpellings(command, options);
        Workspace workspace = Workspace.load(Path.of(required(options, "--workspace")));
        String file = workspace.relativeFile(required(options, "--file"));
        String text = workspace.sources().get(file);
        if (text == null) {
            throw new UsageException("The file " + file + " is not a .java file in the workspace " + workspace.root());
        }
        Outcome outcome;
        switch (command) {
            case "rename" -> {
                int cursor = offset(text, required(options, "--at"));
                String newName = required(options, "--new-name");
                outcome = Rename.run(
                        workspace.sources(), file, cursor, newName, options.containsKey("--allow-dynamic-access"));
            }
            case "extract-iife" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                int start = offset(text, range[0]);
                int end = offset(text, range[1]);
                outcome = ExtractIife.run(workspace.sources(), file, start, end);
            }
            case "extract-method" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                String newName = required(options, "--new-name");
                outcome = ExtractMethod.run(
                        workspace.sources(), file, offset(text, range[0]), offset(text, range[1]), newName);
            }
            case "make-method-static" -> {
                int cursor = offset(text, required(options, "--at"));
                outcome = MakeMethodStatic.run(workspace.sources(), file, cursor, options.get("--receiver-name"));
            }
            case "move-static-member" -> {
                int cursor = offset(text, required(options, "--at"));
                String target = required(options, "--target");
                outcome = MoveStaticMember.run(workspace.sources(), file, cursor, target);
            }
            case "convert-to-instance-method" -> {
                int cursor = offset(text, required(options, "--at"));
                String receiver = required(options, "--receiver");
                outcome = ConvertToInstanceMethod.run(workspace.sources(), file, cursor, receiver);
            }
            case "extract-constant" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                String name = required(options, "--new-name");
                outcome = ExtractConstant.run(
                        workspace.sources(), file, offset(text, range[0]), offset(text, range[1]), name);
            }
            case "remove-unused-import" -> {
                int cursor = offset(text, required(options, "--at"));
                outcome = RemoveUnusedImport.run(workspace.sources(), file, cursor);
            }
            case "return-from-each-branch" -> {
                int cursor = offset(text, required(options, "--at"));
                outcome = ReturnFromEachBranch.run(workspace.sources(), file, cursor);
            }
            case "extract-variable" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                String name = required(options, "--new-name");
                outcome = ExtractVariable.run(
                        workspace.sources(), file, offset(text, range[0]), offset(text, range[1]), name);
            }
            case "inline-variable" -> {
                outcome = InlineVariable.run(workspace.sources(), file, offset(text, required(options, "--at")));
            }
            case "remove-dead-assignment" -> {
                outcome = RemoveDeadAssignment.run(workspace.sources(), file, offset(text, required(options, "--at")));
            }
            case "introduce-guard-clause" -> {
                outcome = IntroduceGuardClause.run(workspace.sources(), file, offset(text, required(options, "--at")));
            }
            case "unroll-loop" -> {
                outcome = UnrollLoop.run(workspace.sources(), file, offset(text, required(options, "--at")));
            }
            case "replace-parameter-with-value" -> {
                outcome = ReplaceParameterWithValue.run(
                        workspace.sources(), file, offset(text, required(options, "--at")));
            }
            case "replace-duplicate-method" -> {
                String duplicateFile = options.containsKey("--duplicate-file")
                        ? workspace.relativeFile(options.get("--duplicate-file"))
                        : file;
                String duplicateText = workspace.sources().get(duplicateFile);
                if (duplicateText == null) {
                    throw new UsageException("The file " + duplicateFile + " is not a .java file in the workspace");
                }
                outcome = ReplaceDuplicateMethod.run(
                        workspace.sources(),
                        file,
                        offset(text, required(options, "--at")),
                        duplicateFile,
                        offset(duplicateText, required(options, "--duplicate-at")));
            }
            case "inline-function" -> {
                outcome = InlineFunction.run(workspace.sources(), file, offset(text, required(options, "--at")));
            }
            case "extract-object-from-arguments" -> {
                outcome = ExtractObjectFromArguments.run(
                        workspace.sources(),
                        file,
                        offset(text, required(options, "--at")),
                        List.of(required(options, "--parameters").split(",")),
                        required(options, "--type-name"),
                        required(options, "--parameter-name"));
            }
            default -> throw new UsageException("Unknown command: " + command + "\n" + USAGE);
        }

        // Only a success has a message; naming the symbols of a refused request could fail.
        boolean showsMessage = options.containsKey("--json") || options.containsKey("--commit-message");
        CommitMessage commit = showsMessage && outcome instanceof Outcome.Success
                ? CommitMessages.of(command, options, workspace, file)
                : null;
        if (options.containsKey("--json")) {
            out.println(Json.write(ProtocolResult.of(workspace, outcome, commit)));
        }
        if (outcome instanceof Outcome.Refused refused) {
            if (!options.containsKey("--json")) {
                print(out, refused.reason());
            }
            return REFUSED;
        }
        Outcome.Success success = (Outcome.Success) outcome;
        if (!options.containsKey("--json")) {
            out.print(UnifiedDiff.of(workspace.sources(), success.edits()));
            success.warnings().forEach(w -> out.println("Warning (" + w.code() + "): " + w.message()));
        }
        if (options.containsKey("--commit-message") && !options.containsKey("--json")) {
            out.println(commit.subject() + "\n\n" + commit.body() + "\n\n" + commit.trailer());
        }
        if (options.containsKey("--apply")) {
            for (var entry :
                    TextEdit.apply(workspace.sources(), success.edits()).entrySet()) {
                if (!entry.getValue().equals(workspace.sources().get(entry.getKey()))) {
                    Files.writeString(
                            workspace.root().resolve(entry.getKey()), entry.getValue(), StandardCharsets.UTF_8);
                }
            }
        }
        return SUCCESS;
    }

    private static void print(PrintStream out, Refusal reason) {
        out.println("Refused (" + reason.code() + "): " + reason.message());
        if (reason.suggestion() != null) {
            out.println("Suggestion: " + reason.suggestion());
        }
    }

    /** Puts the spellings of options that the tool takes into the one that the rest of the code reads. */
    private static void acceptOtherSpellings(String command, Map<String, String> options) throws UsageException {
        for (String unsupported : List.of("--also", "--also-selection-pattern", "--keep-selection-pattern")) {
            if (options.containsKey(unsupported)) {
                throw new UsageException(unsupported + " is not supported yet");
            }
        }
        if (options.containsKey("--allow-dynamic-access") && !"rename".equals(command)) {
            throw new UsageException("Only rename takes --allow-dynamic-access");
        }
        if ("extract-variable".equals(command) && options.containsKey("--name")) {
            options.putIfAbsent("--new-name", options.get("--name"));
        }
        boolean givesMethodToKeep = options.containsKey("--keep-at") || options.containsKey("--keep-file");
        if ("replace-duplicate-method".equals(command) && givesMethodToKeep) {
            if (options.containsKey("--duplicate-at") || options.containsKey("--duplicate-file")) {
                throw new UsageException(
                        "Give the method to keep with --keep-at, or the duplicate with " + "--duplicate-at, not both");
            }
            String keepAt = required(options, "--keep-at");
            String duplicateFile = required(options, "--file");
            options.put("--duplicate-at", required(options, "--at"));
            options.put("--duplicate-file", duplicateFile);
            options.put("--at", keepAt);
            options.put("--file", options.getOrDefault("--keep-file", duplicateFile));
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
        String version = Main.class.getPackage().getImplementationVersion();
        return version == null ? "unknown" : version;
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

    static int offset(String text, String lineColumn) throws UsageException {
        String[] parts = lineColumn.split(":");
        try {
            if (parts.length == 2) {
                int offset = SourceText.offset(text, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                if (offset >= 0) {
                    return offset;
                }
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new UsageException("Not a position in the file: " + lineColumn + " (expected LINE:COLUMN)");
    }

    static final class UsageException extends Exception {
        private static final long serialVersionUID = 1L;

        UsageException(String message) {
            super(message);
        }
    }
}
