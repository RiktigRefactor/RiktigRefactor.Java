package io.github.riktigrefactor.java.cli;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Workspace;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Token;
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
              riktig-java rename --workspace DIR --file FILE --at LINE:COLUMN --new-name NAME [--apply] [--json] [--commit-message]
              riktig-java extract-iife --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java extract-method --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --new-name NAME [--apply] [--json] [--commit-message]
              riktig-java move-static-member --workspace DIR --file FILE --at LINE:COLUMN --target QUALIFIED.NAME [--apply] [--json] [--commit-message]
              riktig-java convert-to-instance-method --workspace DIR --file FILE --at LINE:COLUMN --receiver PARAMETER [--apply] [--json] [--commit-message]
              riktig-java make-method-static --workspace DIR --file FILE --at LINE:COLUMN [--receiver-name NAME] [--apply] [--json] [--commit-message]

              riktig-java extract-constant --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --name NAME [--apply] [--json] [--commit-message]
              riktig-java remove-unused-import --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java return-from-each-branch --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]

              riktig-java extract-variable --workspace DIR --file FILE --range LINE:COLUMN-LINE:COLUMN --name NAME [--apply] [--json] [--commit-message]
              riktig-java inline-variable --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java remove-dead-assignment --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java introduce-guard-clause --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java unroll-loop --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java replace-parameter-with-value --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java replace-duplicate-method --workspace DIR --file FILE --at LINE:COLUMN --duplicate-at LINE:COLUMN [--duplicate-file FILE] [--apply] [--json] [--commit-message]
              riktig-java inline-function --workspace DIR --file FILE --at LINE:COLUMN [--apply] [--json] [--commit-message]
              riktig-java extract-object-from-arguments --workspace DIR --file FILE --at LINE:COLUMN --parameters NAME,NAME --type-name NAME --parameter-name NAME [--apply] [--json] [--commit-message]

              riktig-java skill
              riktig-java install
              riktig-java report-issue
              riktig-java doctor [--workspace DIR] [--json]

            The workspace is a directory (or a build file in it) whose .java files are compiled together.
            Lines and columns are 1-based; columns count Unicode scalar values. A range's end is exclusive.
            By default the change is printed as a diff; --apply writes it, and --json prints the protocol result.
            report-issue prints a draft issue body to fill in and file; it sends nothing.
            doctor reports whether the tool can refactor in the workspace, and what is missing; it changes nothing.

            AI agents: run `riktig-java skill` for instructions on using this tool.
            """;
    static final String TOOL_NAME = "riktig-java";
    private static final String REPOSITORY = "RiktigRefactor/RiktigRefactor.Java";
    private static final Set<String> FLAGS = Set.of("--apply", "--json", "--commit-message");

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
        Workspace workspace = Workspace.load(Path.of(required(options, "--workspace")));
        String file = workspace.relativeFile(required(options, "--file"));
        String text = workspace.sources().get(file);
        if (text == null) {
            throw new UsageException("The file " + file + " is not a .java file in the workspace " + workspace.root());
        }
        Outcome outcome;
        CommitMessage commit;
        switch (command) {
            case "rename" -> {
                int cursor = offset(text, required(options, "--at"));
                String newName = required(options, "--new-name");
                outcome = Rename.run(workspace.sources(), file, cursor, newName);
                String oldName = nameAt(text, cursor);
                SourceText.Position at = SourceText.position(text, cursor);
                commit = new CommitMessage(
                        ". r Rename " + oldName + " to " + newName,
                        "Behavior-preserving rename.",
                        "Refactor: rename java " + file + ":" + at.line() + ":" + at.column() + " " + oldName + " -> "
                                + newName);
            }
            case "extract-iife" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                int start = offset(text, range[0]);
                int end = offset(text, range[1]);
                outcome = ExtractIife.run(workspace.sources(), file, start, end);
                commit = new CommitMessage(
                        ". r Extract Non-capturing Lambda / IIFE in " + file,
                        "Behavior-preserving wrap in an immediately-invoked lambda.",
                        "Refactor: extract-iife java " + file + ":" + options.get("--range"));
            }
            case "extract-method" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                String newName = required(options, "--new-name");
                outcome = ExtractMethod.run(
                        workspace.sources(), file, offset(text, range[0]), offset(text, range[1]), newName);
                commit = commit(
                        "Extract method " + newName, "extract-method", file, options.get("--range") + " " + newName);
            }
            case "make-method-static" -> {
                int cursor = offset(text, required(options, "--at"));
                outcome = MakeMethodStatic.run(workspace.sources(), file, cursor, options.get("--receiver-name"));
                String name = nameAt(text, cursor);
                SourceText.Position at = SourceText.position(text, cursor);
                commit = new CommitMessage(
                        ". r Make " + name + " static",
                        "Behavior-preserving change of an instance method to a static method taking its receiver.",
                        "Refactor: make-method-static java " + file + ":" + at.line() + ":" + at.column());
            }
            case "move-static-member" -> {
                int cursor = offset(text, required(options, "--at"));
                String target = required(options, "--target");
                outcome = MoveStaticMember.run(workspace.sources(), file, cursor, target);
                String name = nameAt(text, cursor);
                SourceText.Position at = SourceText.position(text, cursor);
                commit = new CommitMessage(
                        ". r Move " + name + " to " + target,
                        "Behavior-preserving move of a static member.",
                        "Refactor: move-static-member java " + file + ":" + at.line() + ":" + at.column() + " -> "
                                + target);
            }
            case "convert-to-instance-method" -> {
                int cursor = offset(text, required(options, "--at"));
                String receiver = required(options, "--receiver");
                outcome = ConvertToInstanceMethod.run(workspace.sources(), file, cursor, receiver);
                String name = nameAt(text, cursor);
                SourceText.Position at = SourceText.position(text, cursor);
                commit = new CommitMessage(
                        ". r Move " + name + " to an instance method on " + receiver,
                        "Behavior-preserving move of a static method to an instance method of its parameter's class.",
                        "Refactor: convert-to-instance-method java " + file + ":" + at.line() + ":" + at.column() + " "
                                + receiver);
            }
            case "extract-constant" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                String name = required(options, "--name");
                outcome = ExtractConstant.run(
                        workspace.sources(), file, offset(text, range[0]), offset(text, range[1]), name);
                commit = new CommitMessage(
                        ". r Extract constant " + name,
                        "Behavior-preserving move of a literal to a static final field.",
                        "Refactor: extract-constant java " + file + ":" + options.get("--range") + " " + name);
            }
            case "remove-unused-import" -> {
                int cursor = offset(text, required(options, "--at"));
                outcome = RemoveUnusedImport.run(workspace.sources(), file, cursor);
                commit = new CommitMessage(
                        ". r Remove unused import in " + file,
                        "Behavior-preserving removal of an import that nothing uses.",
                        "Refactor: remove-unused-import java " + file + ":" + options.get("--at"));
            }
            case "return-from-each-branch" -> {
                int cursor = offset(text, required(options, "--at"));
                outcome = ReturnFromEachBranch.run(workspace.sources(), file, cursor);
                commit = new CommitMessage(
                        ". r Return from each branch in " + file,
                        "Behavior-preserving replacement of assignments at the end of each branch with returns.",
                        "Refactor: return-from-each-branch java " + file + ":" + options.get("--at"));
            }
            case "extract-variable" -> {
                String[] range = required(options, "--range").split("-", 2);
                if (range.length != 2) {
                    throw new UsageException("--range must be LINE:COLUMN-LINE:COLUMN");
                }
                String name = required(options, "--name");
                outcome = ExtractVariable.run(
                        workspace.sources(), file, offset(text, range[0]), offset(text, range[1]), name);
                commit = commit(
                        "Extract variable " + name, "extract-variable", file, options.get("--range") + " " + name);
            }
            case "inline-variable" -> {
                outcome = InlineVariable.run(workspace.sources(), file, offset(text, required(options, "--at")));
                commit = commit(
                        "Inline variable " + nameAt(text, offset(text, options.get("--at"))),
                        "inline-variable",
                        file,
                        options.get("--at"));
            }
            case "remove-dead-assignment" -> {
                outcome = RemoveDeadAssignment.run(workspace.sources(), file, offset(text, required(options, "--at")));
                commit = commit(
                        "Remove dead assignment in " + file, "remove-dead-assignment", file, options.get("--at"));
            }
            case "introduce-guard-clause" -> {
                outcome = IntroduceGuardClause.run(workspace.sources(), file, offset(text, required(options, "--at")));
                commit = commit(
                        "Introduce guard clause in " + file, "introduce-guard-clause", file, options.get("--at"));
            }
            case "unroll-loop" -> {
                outcome = UnrollLoop.run(workspace.sources(), file, offset(text, required(options, "--at")));
                commit = commit("Unroll loop in " + file, "unroll-loop", file, options.get("--at"));
            }
            case "replace-parameter-with-value" -> {
                outcome = ReplaceParameterWithValue.run(
                        workspace.sources(), file, offset(text, required(options, "--at")));
                commit = commit(
                        "Replace parameter " + nameAt(text, offset(text, options.get("--at"))) + " with its value",
                        "replace-parameter-with-value",
                        file,
                        options.get("--at"));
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
                commit = commit(
                        "Replace duplicate method with call of " + nameAt(text, offset(text, options.get("--at"))),
                        "replace-duplicate-method",
                        file,
                        options.get("--at") + " " + options.get("--duplicate-at"));
            }
            case "inline-function" -> {
                outcome = InlineFunction.run(workspace.sources(), file, offset(text, required(options, "--at")));
                commit = commit(
                        "Inline " + nameAt(text, offset(text, options.get("--at"))),
                        "inline-function",
                        file,
                        options.get("--at"));
            }
            case "extract-object-from-arguments" -> {
                outcome = ExtractObjectFromArguments.run(
                        workspace.sources(),
                        file,
                        offset(text, required(options, "--at")),
                        List.of(required(options, "--parameters").split(",")),
                        required(options, "--type-name"),
                        required(options, "--parameter-name"));
                commit = commit(
                        "Extract " + options.get("--type-name") + " from arguments",
                        "extract-object-from-arguments",
                        file,
                        options.get("--at"));
            }
            default -> throw new UsageException("Unknown command: " + command + "\n" + USAGE);
        }

        if (options.containsKey("--json")) {
            out.println(Json.write(ProtocolResult.of(workspace, outcome, commit)));
        }
        if (outcome instanceof Outcome.Refused refused) {
            if (!options.containsKey("--json")) {
                out.println("Refused (" + refused.reason().code() + "): "
                        + refused.reason().message());
                if (refused.reason().suggestion() != null) {
                    out.println("Suggestion: " + refused.reason().suggestion());
                }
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

    private static CommitMessage commit(String subject, String refactoring, String file, String location) {
        return new CommitMessage(
                ". r " + subject,
                "Behavior-preserving " + refactoring.replace('-', ' ') + ".",
                "Refactor: " + refactoring + " java " + file + ":" + location);
    }

    private static String nameAt(String text, int cursor) {
        for (Token token : Lexer.tokenize(text)) {
            if (token.kind() == Token.Kind.IDENTIFIER && token.start() <= cursor && cursor <= token.end()) {
                return token.text();
            }
        }
        return "the symbol";
    }

    private static String required(Map<String, String> options, String name) throws UsageException {
        String value = options.get(name);
        if (value == null) {
            throw new UsageException("Missing " + name + "\n" + USAGE);
        }
        return value;
    }

    private static int offset(String text, String lineColumn) throws UsageException {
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
