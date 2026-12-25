package io.github.riktigrefactor.java.mcp;

import static io.github.riktigrefactor.java.mcp.McpServer.ordered;

import io.github.riktigrefactor.java.Explanations;
import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refactoring;
import io.github.riktigrefactor.java.Refactorings;
import io.github.riktigrefactor.java.Request;
import io.github.riktigrefactor.java.protocol.Json;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** The tools of the MCP server: their schemas, and what a call of each does. */
final class Tools {
    private static final String LOCATION_WARNING = """
            It is important to specify accurately the thing to be refactored: serious mistakes have been made by \
            getting this wrong. A wrong location can still succeed, preserving behavior while changing the wrong code. \
            Line and column numbers are easy to get wrong. In selectionPattern, give a regex for the code you intend \
            to change: the whole identifier or keyword for a cursor, or the whole selection for a range. Write it from \
            what you mean to change, not by reading back what is at your line and column, or it checks nothing. To say \
            which occurrence you mean, include the surrounding code and put a group around the target, as in \
            `var (count) = 0;`. Prefer to leave out the line and column: with a group around the target, the tool \
            finds it, and refuses unless the regex matches exactly one place in the file. If you do give the line and \
            column, they point at the target, not at the surrounding code. Use only one capturing group; write any \
            others as `(?:...)`. Escape regex characters such as `(`, `.` and `[`. If the call is refused for a \
            mismatch, correct the line and column or leave them out; do not loosen the regex to something like `.*`.""";

    private static final String RUNS_THE_BUILD = """
            Opening a workspace runs its Maven or Gradle build, also for a preview, and so the code of its build \
            scripts and plugins: use this only on code that the user would build. The first call takes as long as the \
            build, for which it waits up to 20 minutes, or RIKTIG_BUILD_MINUTES; other calls wait for it.""";

    static final String INSTRUCTIONS = """
            riktig-java refactors Java code without changing its behavior, or refuses. Prefer it over editing by hand \
            for every change that one of its tools covers: its checks are there so that a hand edit is not needed. \
            Refactor for a reason, in small steps, and commit a refactoring apart from behavior changes, with the \
            message that the result's commit suggests.

            Every refactoring here is experimental: it might change behavior in cases nobody has found yet. So each \
            call needs options.experimental: true; tell the user that you opt in, review the edits, and run the tests.

            Point at the code with location.selectionPattern. %s

            The default is a preview, which writes nothing; apply: true writes the files. The workspace is the \
            directory of a Maven or Gradle build, or one whose .java files compile together against the JDK alone.

            %s

            Read the warnings and tell the user: visible-outside-workspace means that callers elsewhere may need the \
            same change. When a call is refused, do what its suggestion says, or ask explain_refusal. An allow... \
            option gives up a guarantee, so ask the user first. Do not make the same change by hand without telling \
            the user that nothing has checked it.""".formatted(LOCATION_WARNING, RUNS_THE_BUILD);

    private static final String EXPLAIN_REFUSAL = "explain_refusal";
    private static final String LIST_REFACTORINGS = "list_refactorings";

    private final String bugReportHint;

    Tools(String bugReportHint) {
        this.bugReportHint = bugReportHint;
    }

    List<Object> list() {
        List<Object> tools = new ArrayList<>();
        for (Refactoring refactoring : Refactoring.values()) {
            tools.add(tool(
                    toolName(refactoring), refactoring.description() + " " + RUNS_THE_BUILD, inputSchema(refactoring)));
        }
        tools.add(tool(
                EXPLAIN_REFUSAL,
                "Longer guidance on a refusal or warning code: what the tool found, and what to do next.",
                explainRefusalSchema()));
        tools.add(tool(
                LIST_REFACTORINGS,
                "Lists the refactorings of this server, with what each does, the kind of location it takes, and"
                        + " whether it is experimental.",
                objectSchema(Map.of(), List.of())));
        return tools;
    }

    /** The result of {@code tools/call}. */
    Map<String, Object> call(Map<?, ?> params) throws McpServer.ProtocolError {
        if (!(params.get("name") instanceof String name)) {
            throw McpServer.ProtocolError.invalidParams("tools/call needs the name of a tool");
        }
        Object given = params.containsKey("arguments") ? params.get("arguments") : Map.of();
        Refactoring refactoring = Stream.of(Refactoring.values())
                .filter(r -> toolName(r).equals(name))
                .findFirst()
                .orElse(null);
        Map<String, Object> schema;
        if (refactoring != null) {
            schema = inputSchema(refactoring);
        } else if (EXPLAIN_REFUSAL.equals(name)) {
            schema = explainRefusalSchema();
        } else if (LIST_REFACTORINGS.equals(name)) {
            schema = objectSchema(Map.of(), List.of());
        } else {
            throw McpServer.ProtocolError.invalidParams("Unknown tool: " + name);
        }
        String problem = problem(given, schema, "arguments");
        if (problem != null) {
            return failure(problem);
        }
        Map<?, ?> arguments = (Map<?, ?>) given;
        try {
            if (refactoring != null) {
                return refactor(refactoring, arguments);
            }
            if (EXPLAIN_REFUSAL.equals(name)) {
                return explain((String) arguments.get("code"));
            }
            return success(ordered("refactorings", refactorings()), false);
        } catch (InputException | IOException e) {
            return failure(e.getMessage());
        } catch (RuntimeException | Error e) {
            var trace = new StringWriter();
            e.printStackTrace(new PrintWriter(trace));
            return failure(trace + bugReportHint);
        }
    }

    private static Map<String, Object> refactor(Refactoring refactoring, Map<?, ?> arguments)
            throws IOException, InputException {
        Map<String, Object> options = new HashMap<>();
        if (arguments.get("options") instanceof Map<?, ?> given) {
            for (var entry : given.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Map<?, ?> location) {
                    value = location(location);
                } else if (Refactoring.ADDITIONAL_OCCURRENCES.equals(entry.getKey())) {
                    List<Object> locations = new ArrayList<>();
                    for (Object occurrence : (List<?>) value) {
                        locations.add(location((Map<?, ?>) occurrence));
                    }
                    value = locations;
                }
                options.put((String) entry.getKey(), value);
            }
        }
        Refactorings.Result result = Refactorings.run(
                new Request(
                        refactoring.commandName(),
                        (String) arguments.get("workspace"),
                        location((Map<?, ?>) arguments.get("location")),
                        options),
                "\"experimental\": true in options",
                // The agent makes the commit, so it always gets the message.
                true,
                // A client can show it; the protocol has stdout.
                System.err::println);
        Map<String, Object> structured = result.toProtocol(true);
        if (Boolean.TRUE.equals(arguments.get("apply"))) {
            result.apply();
        }
        return success(structured, result.outcome() instanceof Outcome.Refused);
    }

    private static Request.Location location(Map<?, ?> location) throws InputException {
        return new Request.Location(
                (String) location.get("file"), position(location.get("start")), position(location.get("end")), (String)
                        location.get("selectionPattern"));
    }

    private static Request.Position position(Object position) throws InputException {
        if (!(position instanceof Map<?, ?> map)) {
            return null;
        }
        try {
            return new Request.Position(
                    ((BigDecimal) map.get("line")).intValueExact(), ((BigDecimal) map.get("column")).intValueExact());
        } catch (ArithmeticException e) {
            throw new InputException("A line and a column are whole numbers that a file can have");
        }
    }

    private static Map<String, Object> explain(String code) {
        Map<String, Object> explanation = Explanations.of(code);
        if (explanation == null) {
            return failure("Unknown code: " + code + ". The codes are: " + String.join(", ", Explanations.codes()));
        }
        return success(explanation, false);
    }

    private static List<Object> refactorings() {
        List<Object> refactorings = new ArrayList<>();
        for (Refactoring refactoring : Refactoring.values()) {
            refactorings.add(ordered(
                    "name",
                    toolName(refactoring),
                    "summary",
                    refactoring.summary(),
                    "location",
                    refactoring.locationKind().name().toLowerCase(Locale.ROOT),
                    "experimental",
                    true));
        }
        return refactorings;
    }

    private static Map<String, Object> success(Map<String, Object> structured, boolean isError) {
        return ordered(
                "content",
                List.of(ordered("type", "text", "text", Json.write(structured))),
                "structuredContent",
                structured,
                "isError",
                isError);
    }

    private static Map<String, Object> failure(String message) {
        return ordered("content", List.of(ordered("type", "text", "text", message)), "isError", true);
    }

    private static String toolName(Refactoring refactoring) {
        return refactoring.commandName().replace('-', '_');
    }

    private static Map<String, Object> tool(String name, String description, Map<String, Object> inputSchema) {
        return ordered("name", name, "description", description, "inputSchema", inputSchema);
    }

    private static Map<String, Object> explainRefusalSchema() {
        return objectSchema(
                ordered("code", typed("string", "The code of a refusal or of a warning.")), List.of("code"));
    }

    private static Map<String, Object> inputSchema(Refactoring refactoring) {
        Map<String, Object> options = new LinkedHashMap<>();
        List<String> requiredOptions = new ArrayList<>();
        for (Refactoring.Option option : refactoring.options()) {
            options.put(
                    option.name(),
                    switch (option.type()) {
                        case TEXT -> typed("string", option.description());
                        case FLAG -> typed("boolean", option.description());
                        case NAMES -> {
                            Map<String, Object> names = typed("array", option.description());
                            names.put("items", typed("string", "A name."));
                            yield names;
                        }
                        case LOCATION ->
                            locationSchema(
                                    option.description() + " A cursor; file defaults to that of location.",
                                    List.of("selectionPattern"));
                        case LOCATIONS -> {
                            Map<String, Object> locations = typed("array", option.description());
                            locations.put(
                                    "items",
                                    locationSchema(
                                            "A range; file defaults to that of location.",
                                            List.of("selectionPattern")));
                            yield locations;
                        }
                    });
            if (option.required()) {
                requiredOptions.add(option.name());
            }
        }
        Map<String, Object> optionsSchema = objectSchema(options, requiredOptions);
        optionsSchema.put("description", "The options of the refactoring.");
        String cursorOrRange = refactoring.locationKind() == Refactoring.LocationKind.CURSOR
                ? "A cursor: the whole identifier or keyword."
                : "A range: the whole selection.";
        Map<String, Object> properties = ordered(
                "workspace",
                typed(
                        "string",
                        "The absolute path of the directory of the Maven or Gradle build, or of a directory whose .java"
                                + " files compile together."),
                "location",
                locationSchema(cursorOrRange, List.of("file", "selectionPattern")),
                "options",
                optionsSchema,
                "apply",
                typed("boolean", "Write the edits to the files. The default, false, only previews them."));
        List<String> required = new ArrayList<>(List.of("workspace", "location"));
        if (!requiredOptions.isEmpty()) {
            required.add("options");
        }
        return objectSchema(properties, required);
    }

    private static Map<String, Object> locationSchema(String description, List<String> required) {
        Map<String, Object> schema = objectSchema(
                ordered(
                        "file",
                        typed("string", "The file, relative to the workspaceRoot of results, or absolute."),
                        "selectionPattern",
                        typed("string", LOCATION_WARNING),
                        "start",
                        positionSchema("The 1-based start of the target; columns count Unicode scalar values."),
                        "end",
                        positionSchema("Just after the end of a range. Leave it out for a cursor.")),
                required);
        schema.put("description", description);
        return schema;
    }

    private static Map<String, Object> positionSchema(String description) {
        Map<String, Object> schema = objectSchema(
                ordered("line", typed("integer", "1-based line."), "column", typed("integer", "1-based column.")),
                List.of("line", "column"));
        schema.put("description", description);
        return schema;
    }

    private static Map<String, Object> typed(String type, String description) {
        return ordered("type", type, "description", description);
    }

    private static Map<String, Object> objectSchema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = ordered("type", "object", "properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        schema.put("additionalProperties", false);
        return schema;
    }

    /** Why the value does not fit the schema, for the kinds of schema that this class writes, or null. */
    private static String problem(Object value, Map<?, ?> schema, String path) {
        String type = (String) schema.get("type");
        boolean fits = switch (type) {
            case "object" -> value instanceof Map<?, ?>;
            case "array" -> value instanceof List<?>;
            case "string" -> value instanceof String;
            case "boolean" -> value instanceof Boolean;
            case "integer" ->
                value instanceof BigDecimal number
                        && number.stripTrailingZeros().scale() <= 0;
            default -> false;
        };
        if (!fits) {
            return path + " must be of type " + type;
        }
        if (value instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                String problem = problem(list.get(i), (Map<?, ?>) schema.get("items"), path + "[" + i + "]");
                if (problem != null) {
                    return problem;
                }
            }
        }
        if (value instanceof Map<?, ?> object) {
            Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
            if (schema.get("required") instanceof List<?> required) {
                for (Object name : required) {
                    if (!object.containsKey(name)) {
                        return path + " lacks the required property " + name;
                    }
                }
            }
            for (var entry : object.entrySet()) {
                if (!(properties.get(entry.getKey()) instanceof Map<?, ?> property)) {
                    return path + " has no property " + entry.getKey();
                }
                String problem = problem(entry.getValue(), property, path + "." + entry.getKey());
                if (problem != null) {
                    return problem;
                }
            }
        }
        return null;
    }
}
