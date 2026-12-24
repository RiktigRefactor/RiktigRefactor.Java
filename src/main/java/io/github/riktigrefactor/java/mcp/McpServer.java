package io.github.riktigrefactor.java.mcp;

import io.github.riktigrefactor.java.protocol.Json;
import io.github.riktigrefactor.java.protocol.JsonReader;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A Model Context Protocol server on stdio (the specification's library-cli-mcp-and-editor-interfaces.md#mcp): one
 * JSON-RPC message per line, until the input ends. Calls of tools are carried out one at a time, because each can run a
 * build and write files; other requests, such as a ping, are answered meanwhile. It serves clients of protocol version
 * 2026-07-28, which say their version in every request, and of 2025-11-25, which start with {@code initialize}.
 *
 * <p>It is written by hand because the official Java SDK serves each of those two versions with a server of its own,
 * and neither server takes the other's clients.
 */
public final class McpServer {
    static final String CURRENT_VERSION = "2026-07-28";
    static final String HANDSHAKE_VERSION = "2025-11-25";

    private static final int PARSE_ERROR = -32700;
    private static final int INVALID_REQUEST = -32600;
    private static final int METHOD_NOT_FOUND = -32601;
    private static final int INVALID_PARAMS = -32602;
    private static final int INTERNAL_ERROR = -32603;
    private static final int UNSUPPORTED_PROTOCOL_VERSION = -32022;

    private static final String META_PREFIX = "io.modelcontextprotocol/";

    private final String version;
    private final Tools tools;
    private volatile boolean initialized;

    /** @param bugReportHint what a crash report ends with. */
    public McpServer(String version, String bugReportHint) {
        this.version = version;
        this.tools = new Tools(bugReportHint);
    }

    /** Serves until the input ends. Nothing but protocol messages is written to {@code out}. */
    public void serve(InputStream in, PrintStream out) throws IOException {
        var lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        try (ExecutorService calls = Executors.newSingleThreadExecutor()) {
            for (String line = lines.readLine(); line != null && !out.checkError(); line = lines.readLine()) {
                if (line.isBlank()) {
                    continue;
                }
                String message = line;
                if (isCallOfATool(message)) {
                    calls.execute(() -> respond(message, out));
                } else {
                    respond(message, out);
                }
            }
        }
    }

    private static boolean isCallOfATool(String line) {
        try {
            return JsonReader.read(line) instanceof Map<?, ?> request && "tools/call".equals(request.get("method"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void respond(String line, PrintStream out) {
        String response = answer(line);
        if (response != null) {
            byte[] bytes = (response + "\n").getBytes(StandardCharsets.UTF_8);
            synchronized (out) {
                out.write(bytes, 0, bytes.length);
                out.flush();
            }
        }
    }

    /** A failure that JSON-RPC reports as an error response. */
    static final class ProtocolError extends Exception {
        private static final long serialVersionUID = 1L;

        private final int code;
        private final transient Object data;

        ProtocolError(int code, String message) {
            this(code, message, null);
        }

        private ProtocolError(int code, String message, Object data) {
            super(message);
            this.code = code;
            this.data = data;
        }

        static ProtocolError invalidParams(String message) {
            return new ProtocolError(INVALID_PARAMS, message);
        }
    }

    /** The response to one line, or null when the line needs none. */
    private String answer(String line) {
        Object message;
        try {
            message = JsonReader.read(line);
        } catch (IllegalArgumentException e) {
            return error(null, new ProtocolError(PARSE_ERROR, e.getMessage()));
        }
        if (!(message instanceof Map<?, ?> request)) {
            return error(null, new ProtocolError(INVALID_REQUEST, "A message is one JSON object"));
        }
        Object id = request.get("id");
        boolean hasId = request.containsKey("id");
        if (!(request.get("method") instanceof String method)) {
            // The server asks the client nothing, so a response has nothing to answer.
            if (request.containsKey("result") || request.containsKey("error")) {
                return null;
            }
            return error(null, new ProtocolError(INVALID_REQUEST, "A request has a method"));
        }
        if (!hasId) {
            return null;
        }
        if (!(id instanceof String || id instanceof BigDecimal)) {
            return error(null, new ProtocolError(INVALID_REQUEST, "An id is a string or a number"));
        }
        try {
            if (!"2.0".equals(request.get("jsonrpc"))) {
                throw new ProtocolError(INVALID_REQUEST, "The jsonrpc member must be \"2.0\"");
            }
            Object params = request.containsKey("params") ? request.get("params") : Map.of();
            if (!(params instanceof Map<?, ?> parameters)) {
                throw ProtocolError.invalidParams("params must be an object");
            }
            Map<String, Object> response = envelope(id);
            response.put("result", result(method, parameters));
            return Json.writeLine(response);
        } catch (ProtocolError e) {
            return error(id, e);
        } catch (RuntimeException | Error e) {
            var trace = new StringWriter();
            e.printStackTrace(new PrintWriter(trace));
            return error(id, new ProtocolError(INTERNAL_ERROR, trace.toString()));
        }
    }

    private Map<String, Object> result(String method, Map<?, ?> params) throws ProtocolError {
        Map<?, ?> meta = params.get("_meta") instanceof Map<?, ?> given ? given : Map.of();
        Object requested = meta.get(META_PREFIX + "protocolVersion");
        if (requested != null || "server/discover".equals(method)) {
            checkRequestMetadata(requested, meta);
            return currentResult(method, params);
        }
        return switch (method) {
            case "initialize" -> {
                initialized = true;
                yield initializeResult();
            }
            case "ping" -> Map.of();
            default -> {
                if (!initialized) {
                    throw ProtocolError.invalidParams(
                            "Missing _meta " + META_PREFIX + "protocolVersion, and no initialize request came first");
                }
                yield methodResult(method, params);
            }
        };
    }

    private static void checkRequestMetadata(Object requested, Map<?, ?> meta) throws ProtocolError {
        if (!(requested instanceof String protocolVersion)) {
            throw ProtocolError.invalidParams("Missing _meta " + META_PREFIX + "protocolVersion");
        }
        if (!CURRENT_VERSION.equals(protocolVersion)) {
            throw new ProtocolError(
                    UNSUPPORTED_PROTOCOL_VERSION,
                    "Unsupported protocol version",
                    ordered("supported", List.of(CURRENT_VERSION), "requested", protocolVersion));
        }
        if (!(meta.get(META_PREFIX + "clientCapabilities") instanceof Map<?, ?>)) {
            throw ProtocolError.invalidParams("Missing _meta " + META_PREFIX + "clientCapabilities");
        }
    }

    /** A result in the shape of the version that says so in every request. */
    private Map<String, Object> currentResult(String method, Map<?, ?> params) throws ProtocolError {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resultType", "complete");
        if ("server/discover".equals(method)) {
            result.put("supportedVersions", List.of(CURRENT_VERSION));
            result.put("capabilities", Map.of("tools", Map.of()));
            result.put("instructions", Tools.INSTRUCTIONS);
        } else {
            result.putAll(methodResult(method, params));
        }
        if ("server/discover".equals(method) || "tools/list".equals(method)) {
            // The answer is the same for everyone, and changes only with the version of the tool.
            result.put("ttlMs", 3_600_000);
            result.put("cacheScope", "public");
        }
        result.put("_meta", Map.of(META_PREFIX + "serverInfo", serverInfo()));
        return result;
    }

    private Map<String, Object> initializeResult() {
        return ordered(
                "protocolVersion",
                HANDSHAKE_VERSION,
                "capabilities",
                Map.of("tools", Map.of()),
                "serverInfo",
                serverInfo(),
                "instructions",
                Tools.INSTRUCTIONS);
    }

    private Map<String, Object> methodResult(String method, Map<?, ?> params) throws ProtocolError {
        return switch (method) {
            case "tools/list" -> ordered("tools", tools.list());
            case "tools/call" -> tools.call(params);
            default -> throw new ProtocolError(METHOD_NOT_FOUND, "Unknown method: " + method);
        };
    }

    private Map<String, Object> serverInfo() {
        return ordered("name", "riktig-java", "version", version);
    }

    private static Map<String, Object> envelope(Object id) {
        return ordered("jsonrpc", "2.0", "id", id);
    }

    private static String error(Object id, ProtocolError e) {
        Map<String, Object> error = ordered("code", e.code, "message", e.getMessage());
        if (e.data != null) {
            error.put("data", e.data);
        }
        Map<String, Object> response = envelope(id);
        response.put("error", error);
        return Json.writeLine(response);
    }

    static Map<String, Object> ordered(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return map;
    }
}
