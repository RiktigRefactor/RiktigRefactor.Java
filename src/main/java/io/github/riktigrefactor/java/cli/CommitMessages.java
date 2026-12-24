package io.github.riktigrefactor.java.cli;

import io.github.riktigrefactor.java.Workspace;
import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.protocol.ProtocolResult.CommitMessage;
import io.github.riktigrefactor.java.protocol.SourceText;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The suggested commit message of a refactoring that succeeded (the specification's commit-message-generation.md).
 * The names in the subject come from the sources as they were before the change.
 */
final class CommitMessages {
    private static final Set<String> SMALL_WORDS = Set.of("from", "with", "to", "into");

    private final Map<String, String> options;
    private final String file;
    private final String text;
    private final SourceNames names;

    private CommitMessages(Map<String, String> options, Workspace workspace, String file) {
        this.options = options;
        this.file = file;
        this.text = workspace.sources().get(file);
        this.names = new SourceNames(workspace.sources());
    }

    /** For options that the refactoring has already accepted. */
    static CommitMessage of(String command, Map<String, String> options, Workspace workspace, String file)
            throws IOException, Main.UsageException {
        var messages = new CommitMessages(options, workspace, file);
        String duplicateFile = options.containsKey("--duplicate-file")
                ? workspace.relativeFile(options.get("--duplicate-file"))
                : file;
        return new CommitMessage(
                ". r " + messages.subject(command, duplicateFile),
                "Behavior-preserving " + titleCase(command) + ".",
                "Refactor: " + command + " java " + file + ":" + messages.trailerDetails(command));
    }

    private String subject(String command, String duplicateFile) throws Main.UsageException {
        return switch (command) {
            case "rename" -> {
                String oldName = names.renamedSymbol(file, cursor());
                String qualifier = oldName.substring(0, oldName.lastIndexOf('.') + 1);
                yield "Rename `" + oldName + "` -> `" + qualifier + options.get("--new-name") + "`";
            }
            case "extract-constant" ->
                "Extract Constant `" + names.enclosingType(file, beforeSelection()) + "." + options.get("--new-name")
                        + "`";
            case "extract-variable" ->
                "Extract Variable `" + options.get("--new-name") + "` in `"
                        + names.enclosingMember(file, beforeSelection()) + "`";
            case "extract-iife" -> "Extract IIFE in `" + names.enclosingMember(file, beforeSelection()) + "`";
            case "extract-method" ->
                "Extract Method `" + names.enclosingType(file, beforeSelection()) + "." + options.get("--new-name")
                        + "` from `" + names.enclosingMember(file, beforeSelection()) + "`";
            case "extract-object-from-arguments" ->
                "Extract Object `" + options.get("--type-name") + "` from Arguments of `"
                        + names.enclosingMember(file, cursor()) + "`";
            case "inline-function" -> "Inline Function `" + names.symbol(file, cursor()) + "`";
            case "make-method-static" -> "Make Static `" + names.symbol(file, cursor()) + "`";
            case "convert-to-instance-method" ->
                "Make Instance `" + names.symbol(file, cursor()) + "` on `"
                        + names.parameterType(file, cursor(), options.get("--receiver")) + "`";
            case "move-static-member" -> names.move(file, cursor(), options.get("--target"));
            case "replace-duplicate-method" ->
                "Replace `"
                        + names.method(
                                duplicateFile, Main.offset(names.text(duplicateFile), options.get("--duplicate-at")))
                        + "` with `" + names.method(file, cursor()) + "`";
            case "replace-parameter-with-value" -> {
                String parameter = names.parameter(file, cursor());
                int dot = parameter.lastIndexOf('.');
                yield "Replace Parameter `" + parameter.substring(dot + 1) + "` of `" + parameter.substring(0, dot)
                        + "` with Value";
            }
            case "inline-variable" -> "Inline Variable " + localInMember(names.variable(file, cursor()));
            case "remove-dead-assignment" -> "Remove Dead Assignment " + localInMember(names.assigned(file, cursor()));
            case "remove-unused-import" -> "Remove Unused Import `" + names.imported(file, cursor()) + "`";
            case "return-from-each-branch", "introduce-guard-clause", "unroll-loop" ->
                titleCase(command) + " in `" + names.enclosingMember(file, cursor()) + "`";
            default -> throw new IllegalArgumentException("No commit subject for " + command);
        };
    }

    /** {@code Order.total.count} becomes {@code `count` in `Order.total`}. */
    private static String localInMember(String qualifiedLocal) {
        int dot = qualifiedLocal.lastIndexOf('.');
        return "`" + qualifiedLocal.substring(dot + 1) + "` in `" + qualifiedLocal.substring(0, dot) + "`";
    }

    /** What follows the file name in the {@code Refactor:} trailer. */
    private String trailerDetails(String command) throws Main.UsageException {
        return switch (command) {
            case "rename" -> position() + " " + nameAtCursor() + " -> " + options.get("--new-name");
            case "extract-method" -> options.get("--range") + " " + options.get("--new-name");
            case "extract-constant", "extract-variable" -> options.get("--range") + " " + options.get("--new-name");
            case "extract-iife" -> options.get("--range");
            case "make-method-static" -> position();
            case "move-static-member" -> position() + " -> " + options.get("--target");
            case "convert-to-instance-method" -> position() + " " + options.get("--receiver");
            case "replace-duplicate-method" -> options.get("--at") + " " + options.get("--duplicate-at");
            default -> options.get("--at");
        };
    }

    private int cursor() throws Main.UsageException {
        return Main.offset(text, options.get("--at"));
    }

    /**
     * The offset just before the selection. A declaration that holds it holds the selection, and is not one that the
     * selection starts with, such as a local class.
     */
    private int beforeSelection() throws Main.UsageException {
        return Main.offset(text, options.get("--range").split("-", 2)[0]) - 1;
    }

    private String position() throws Main.UsageException {
        SourceText.Position position = SourceText.position(text, cursor());
        return position.line() + ":" + position.column();
    }

    private String nameAtCursor() throws Main.UsageException {
        int cursor = cursor();
        return Lexer.tokenize(text).stream()
                .filter(token -> token.kind() == Token.Kind.IDENTIFIER)
                .filter(token -> token.start() <= cursor && cursor <= token.end())
                .map(Token::text)
                .findFirst()
                .orElseThrow();
    }

    /** {@code replace-parameter-with-value} becomes {@code Replace Parameter with Value}. */
    private static String titleCase(String command) {
        return Stream.of(command.split("-"))
                .map(word -> {
                    if ("iife".equals(word)) {
                        return "IIFE";
                    }
                    return SMALL_WORDS.contains(word)
                            ? word
                            : Character.toUpperCase(word.charAt(0)) + word.substring(1);
                })
                .collect(Collectors.joining(" "));
    }
}
