package io.github.riktigrefactor.java.commit;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refactoring;
import io.github.riktigrefactor.java.Request;
import io.github.riktigrefactor.java.Tool;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import io.github.riktigrefactor.java.protocol.Json;
import io.github.riktigrefactor.java.protocol.ProtocolResult.CommitMessage;
import io.github.riktigrefactor.java.protocol.SourceText;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The suggested commit message of a refactoring that succeeded (the specification's commit-message-generation.md).
 * The names in the subject come from the sources as they were before the change.
 */
public final class CommitMessages {
    private static final Set<Refactoring> ONLY_COMMENTS =
            Set.of(Refactoring.CHANGE_COMMENT, Refactoring.REMOVE_COMMENT);
    private static final Set<String> SMALL_WORDS = Set.of("from", "with", "to", "into");

    /** A request that has succeeded, with its location as offsets. */
    public record Target(
            Refactoring refactoring,
            Map<String, String> sources,
            String file,
            int start,
            int end,
            Map<String, Object> options,
            String keepFile,
            int keepStart) {}

    private final Target target;
    private final String file;
    private final String text;
    private final SourceNames names;

    private CommitMessages(Target target) {
        this.target = target;
        this.file = target.file();
        this.text = target.sources().get(file);
        this.names = new SourceNames(target.sources());
    }

    /** The outcome of the same request with other options, with every check that the success has passed. */
    public interface Rerun {
        Outcome with(Map<String, Object> options) throws IOException;
    }

    /**
     * For a request that the refactoring has accepted. Runs it again without each {@code allow…} option that is on.
     */
    public static CommitMessage of(Target target, Outcome.Success success, Rerun rerun) throws IOException {
        List<String> reliedOn = allowOptionsReliedOn(target.options(), success, rerun);
        var messages = new CommitMessages(target);
        String command = target.refactoring().commandName();
        String subject = messages.subject(command);
        String body = titleCase(command) + ".";
        List<String> warned =
                codes(success, Set.of(WarningCodes.Kind.SOMETHING_MAY_BREAK, WarningCodes.Kind.OUTSIDE_THE_WORKSPACE));
        List<String> forTools = codes(success, Set.of(WarningCodes.Kind.OTHER_TOOLS));
        String tools =
                forTools.isEmpty() ? "" : "\nOther tools may be affected: warned " + String.join(", ", forTools) + ".";
        String intention = ONLY_COMMENTS.contains(target.refactoring()) ? "c " : "r ";
        boolean isProven = reliedOn.isEmpty()
                && warned.stream()
                        .allMatch(code -> WarningCodes.kindOf(code) == WarningCodes.Kind.OUTSIDE_THE_WORKSPACE);
        if (isProven) {
            String outside = warned.isEmpty()
                    ? ""
                    : "\nCode outside the workspace may be affected: warned " + String.join(", ", warned) + ".";
            return new CommitMessage(
                    ". " + intention + subject, "Behavior-preserving " + body + outside + tools, messages.trailer());
        }
        List<String> reasons = new ArrayList<>();
        if (!reliedOn.isEmpty()) {
            reasons.add("relied on " + String.join(", ", reliedOn));
        }
        if (!warned.isEmpty()) {
            reasons.add("warned " + String.join(", ", warned));
        }
        return new CommitMessage(
                "! " + intention + subject,
                body + "\nBehavior may change: " + String.join("; ", reasons) + "." + tools,
                messages.trailer());
    }

    private static List<String> codes(Outcome.Success success, Set<WarningCodes.Kind> kinds) {
        return success.warnings().stream()
                .map(Warning::code)
                .filter(code -> kinds.contains(WarningCodes.kindOf(code)))
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * The {@code allow…} options without which the request would be refused, or would make other edits. An option that
     * is not needed is left out of the runs after it, so of two options that cover for each other one is relied on.
     */
    static List<String> allowOptionsReliedOn(Map<String, Object> options, Outcome.Success success, Rerun rerun)
            throws IOException {
        Map<String, Object> needed = new LinkedHashMap<>(options);
        List<String> reliedOn = new ArrayList<>();
        for (String name : new TreeSet<>(options.keySet())) {
            if (!name.startsWith("allow") || Boolean.FALSE.equals(options.get(name))) {
                continue;
            }
            Map<String, Object> without = new LinkedHashMap<>(needed);
            without.remove(name);
            if (rerun.with(without) instanceof Outcome.Success other
                    && other.edits().equals(success.edits())) {
                needed = without;
            } else {
                reliedOn.add(name);
            }
        }
        return reliedOn;
    }

    private String subject(String command) {
        String newName = (String) target.options().get("newName");
        int cursor = target.start();
        // A declaration that holds the offset just before a selection holds the selection, and is not one that the
        // selection starts with, such as a local class.
        int beforeSelection = target.start() - 1;
        return switch (command) {
            case "rename" -> {
                String oldName = names.renamedSymbol(file, cursor);
                String qualifier = oldName.substring(0, oldName.lastIndexOf('.') + 1);
                yield "Rename `" + oldName + "` -> `" + qualifier + newName + "`";
            }
            case "extract-constant" ->
                "Extract Constant `" + names.enclosingType(file, beforeSelection) + "." + newName + "`";
            case "extract-variable" ->
                "Extract Variable `" + newName + "` in `" + names.enclosingMember(file, beforeSelection) + "`";
            case "extract-iife" -> "Extract IIFE in `" + names.enclosingMember(file, beforeSelection) + "`";
            case "extract-method" ->
                "Extract Method `" + names.enclosingType(file, beforeSelection) + "." + newName + "` from `"
                        + names.enclosingMember(file, beforeSelection) + "`";
            case "extract-object-from-arguments" ->
                "Extract Object `" + target.options().get("typeName") + "` from Arguments of `"
                        + names.enclosingMember(file, cursor) + "`";
            case "inline-function" -> "Inline Function `" + names.symbol(file, cursor) + "`";
            case "make-method-static" -> "Make Static `" + names.symbol(file, cursor) + "`";
            case "convert-to-instance-method" ->
                "Make Instance `" + names.symbol(file, cursor) + "` on `"
                        + names.parameterType(
                                file, cursor, (String) target.options().get("receiver")) + "`";
            case "move-static-member" ->
                names.move(file, cursor, (String) target.options().get("target"));
            case "replace-duplicate-method" ->
                "Replace Duplicate `" + names.method(file, cursor) + "` with `"
                        + names.method(target.keepFile(), target.keepStart()) + "`";
            case "replace-parameter-with-value" -> {
                String parameter = names.parameter(file, cursor);
                int dot = parameter.lastIndexOf('.');
                yield "Replace Parameter `" + parameter.substring(dot + 1) + "` of `" + parameter.substring(0, dot)
                        + "` with Value";
            }
            case "inline-variable" -> "Inline Variable " + localInMember(names.variable(file, cursor));
            case "remove-dead-assignment" -> "Remove Dead Assignment " + localInMember(names.assigned(file, cursor));
            case "remove-unused-import" -> "Remove Unused Import `" + names.imported(file, cursor) + "`";
            case "return-from-each-branch", "introduce-guard-clause", "unroll-loop" ->
                titleCase(command) + " in `" + names.enclosingMember(file, cursor) + "`";
            case "change-comment", "remove-comment" ->
                titleCase(command) + " in `" + names.commented(file, target.start()) + "`";
            default -> throw new IllegalArgumentException("No commit subject for " + command);
        };
    }

    /** {@code Order.total.count} becomes {@code `count` in `Order.total`}. */
    private static String localInMember(String qualifiedLocal) {
        int dot = qualifiedLocal.lastIndexOf('.');
        return "`" + qualifiedLocal.substring(dot + 1) + "` in `" + qualifiedLocal.substring(0, dot) + "`";
    }

    /** Every trailer line: what to replay, and with which version of the tool. */
    private String trailer() {
        String location = file + ":" + position(text, target.start());
        if (target.refactoring().locationKind() == Refactoring.LocationKind.RANGE) {
            location += "-" + position(text, target.end());
        }
        Map<String, Object> options = new TreeMap<>(target.options());
        // The opt-in changes no edit, so whoever replays the refactoring gives it.
        options.remove(Refactoring.EXPERIMENTAL);
        String json = "";
        if (!options.isEmpty()) {
            options.replaceAll((name, value) -> asInTheProtocol(value));
            json = " " + Json.writeCompact(options);
        }
        return "Refactor: " + target.refactoring().commandName() + " java " + location + json + "\nRefactor-Tool: "
                + Tool.NAME + " " + Tool.version();
    }

    /** An option's value as the request's JSON has it, with the keys of its objects sorted. */
    private static Object asInTheProtocol(Object value) {
        return switch (value) {
            case Request.Location location -> {
                Map<String, Object> map = new TreeMap<>();
                putIfGiven(map, "file", location.file());
                putIfGiven(map, "start", asInTheProtocol(location.start()));
                putIfGiven(map, "end", asInTheProtocol(location.end()));
                putIfGiven(map, "selectionPattern", location.selectionPattern());
                yield map;
            }
            case Request.Position position ->
                new TreeMap<>(Map.of("line", position.line(), "column", position.column()));
            case List<?> list ->
                list.stream().map(CommitMessages::asInTheProtocol).toList();
            case null -> null;
            default -> value;
        };
    }

    private static void putIfGiven(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }

    private static String position(String text, int offset) {
        SourceText.Position position = SourceText.position(text, offset);
        return position.line() + ":" + position.column();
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
