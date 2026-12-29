package io.github.riktigrefactor.java.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Starts {@code riktig-java mcp} as a process and speaks the protocol with it. */
class McpServerTests {
    private static final String PROGRAM = """
            class Program {
                static int twice(int count) {
                    return count * 2;
                }
            }
            """;
    private static final String CURRENT_META = """
            "_meta": {"io.modelcontextprotocol/protocolVersion": "2026-07-28", \
            "io.modelcontextprotocol/clientCapabilities": {}}""";

    private final ObjectMapper json = new ObjectMapper();

    @TempDir
    Path workspace;

    private Process server;
    private Writer toServer;
    private BufferedReader fromServer;
    private int lastId;

    @BeforeEach
    void startServer() throws IOException {
        Files.writeString(workspace.resolve("Program.java"), PROGRAM);
        var builder = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-cp",
                        System.getProperty("java.class.path"),
                        Main.class.getName(),
                        "mcp")
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        server = builder.start();
        toServer = new OutputStreamWriter(server.getOutputStream(), StandardCharsets.UTF_8);
        fromServer = new BufferedReader(new InputStreamReader(server.getInputStream(), StandardCharsets.UTF_8));
    }

    @AfterEach
    void endServer() throws IOException, InterruptedException {
        toServer.close();
        // The server ends when its input does, having written nothing that no test read.
        assertEquals(null, fromServer.readLine());
        assertTrue(server.waitFor(60, TimeUnit.SECONDS));
        assertEquals(0, server.exitValue());
    }

    private JsonNode send(String line) throws IOException {
        toServer.write(line + "\n");
        toServer.flush();
        JsonNode response = json.readTree(fromServer.readLine());
        assertEquals("2.0", response.path("jsonrpc").asString());
        return response;
    }

    private JsonNode request(String method, String params) throws IOException {
        String all = params.isEmpty() ? CURRENT_META : CURRENT_META + ", " + params;
        return send("{\"jsonrpc\": \"2.0\", \"id\": " + ++lastId + ", \"method\": \"" + method + "\", \"params\": {"
                + all + "}}");
    }

    private JsonNode call(String tool, String arguments) throws IOException {
        return request("tools/call", "\"name\": \"" + tool + "\", \"arguments\": " + arguments)
                .path("result");
    }

    private JsonNode rename(String options, String extra) throws IOException {
        return call("rename", """
                {"workspace": %s, "location": {"file": "Program.java", "selectionPattern": "int (count)\\\\)"}, \
                "options": %s%s}""".formatted(json.writeValueAsString(workspace.toString()), options, extra));
    }

    private String program() throws IOException {
        return Files.readString(workspace.resolve("Program.java"));
    }

    @Test
    void aClientWithAHandshakeListsTheTools() throws IOException {
        JsonNode initialized = send("""
                {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2025-11-25", \
                "capabilities": {}, "clientInfo": {"name": "test", "version": "1"}}}""");
        assertEquals("2025-11-25", initialized.at("/result/protocolVersion").asString());
        assertTrue(initialized.at("/result/instructions").asString().contains("selectionPattern"));
        toServer.write("{\"jsonrpc\": \"2.0\", \"method\": \"notifications/initialized\"}\n");

        JsonNode tools = send("{\"jsonrpc\": \"2.0\", \"id\": 2, \"method\": \"tools/list\"}")
                .at("/result/tools");

        List<String> names = new ArrayList<>();
        tools.forEach(tool -> names.add(tool.path("name").asString()));
        assertEquals(22, names.size(), names.toString());
        assertTrue(names.containsAll(List.of("rename", "extract_method", "explain_refusal", "list_refactorings")));
        tools.forEach(tool -> {
            if (!tool.path("name").asString().contains("_refusal")
                    && !tool.path("name").asString().startsWith("list_")) {
                assertTrue(tool.path("description").asString().startsWith("Experimental, needs options.experimental"));
                assertFalse(tool.at("/inputSchema/additionalProperties").asBoolean(true));
            }
        });
    }

    @Test
    void aCurrentClientDiscoversTheServer() throws IOException {
        JsonNode result = request("server/discover", "").path("result");

        assertEquals("complete", result.path("resultType").asString());
        assertEquals("2026-07-28", result.at("/supportedVersions/0").asString());
        assertEquals(
                "riktig-java",
                result.path("_meta")
                        .path("io.modelcontextprotocol/serverInfo")
                        .path("name")
                        .asString());
    }

    @Test
    void aPreviewHasTheEditsAndWritesNothing() throws IOException {
        JsonNode result = rename("{\"newName\": \"n\", \"experimental\": true}", "");

        assertFalse(result.path("isError").asBoolean(), result.toString());
        assertEquals("success", result.at("/structuredContent/status").asString());
        assertEquals("n", result.at("/structuredContent/edits/0/newText").asString());
        assertEquals(
                "Refactor: rename java Program.java:2:26 {\"newName\":\"n\"}\nRefactor-Tool: riktig-java unknown",
                result.at("/structuredContent/commit/trailer").asString());
        assertEquals(
                result.path("structuredContent"),
                json.readTree(result.at("/content/0/text").asString()));
        assertEquals(PROGRAM, program());
    }

    @Test
    void theCommitNamesAWarningAboutCodeOutsideTheWorkspace() throws IOException {
        Files.writeString(
                workspace.resolve("Program.java"),
                "public class Program {\n    public static int twice(int count) {\n        return count * 2;\n    }\n}\n");

        JsonNode commit = call("rename", """
                {"workspace": %s, "location": {"file": "Program.java", "selectionPattern": "int (twice)"}, \
                "options": {"newName": "doubled", "experimental": true}}""".formatted(json.writeValueAsString(workspace.toString())))
                .at("/structuredContent/commit");

        assertEquals(
                ". r Rename `Program.twice` -> `Program.doubled`",
                commit.path("subject").asString());
        assertEquals(
                "Behavior-preserving Rename.\nCode outside the workspace may be affected: warned visible-outside-workspace.",
                commit.path("body").asString());
    }

    @Test
    void otherRequestsAreAnsweredWhileABuildRuns() throws IOException {
        assumeTrue(File.separatorChar == '/', "The fake build is a shell script");
        Files.writeString(workspace.resolve("pom.xml"), "<project/>");
        Files.writeString(
                workspace.resolve("mvnw"), "while [ ! -e '" + workspace + "/go' ]; do sleep 0.1; done\nexit 1\n");
        toServer.write("""
                {"jsonrpc": "2.0", "id": "slow", "method": "tools/call", "params": {%s, "name": "rename", "arguments": \
                {"workspace": %s, "location": {"file": "Program.java", "selectionPattern": "int (count)\\\\)"}, \
                "options": {"newName": "n", "experimental": true}}}}
                """.formatted(CURRENT_META, json.writeValueAsString(workspace.toString())));

        assertFalse(request("tools/list", "").at("/result/tools").isEmpty());

        Files.writeString(workspace.resolve("go"), "");
        assertEquals("slow", json.readTree(fromServer.readLine()).path("id").asString());
    }

    @Test
    void applyWritesTheEdits() throws IOException {
        JsonNode result = rename("{\"newName\": \"n\", \"experimental\": true}", ", \"apply\": true");

        assertFalse(result.path("isError").asBoolean(), result.toString());
        assertEquals(PROGRAM.replace("count", "n"), program());
    }

    @Test
    void aRefusalIsAnErrorWithItsReasonsAndWritesNothing() throws IOException {
        JsonNode result = rename("{\"newName\": \"int\", \"experimental\": true}", ", \"apply\": true");

        assertTrue(result.path("isError").asBoolean());
        assertEquals(
                "invalid-identifier",
                result.at("/structuredContent/reasons/0/code").asString());
        assertEquals(PROGRAM, program());
    }

    @Test
    void anExperimentalRefactoringNeedsTheOption() throws IOException {
        JsonNode result = rename("{\"newName\": \"n\"}", ", \"apply\": true");

        assertTrue(result.path("isError").asBoolean());
        assertEquals(
                "experimental-refactoring",
                result.at("/structuredContent/reasons/0/code").asString());
        assertEquals(PROGRAM, program());
    }

    @Test
    void aMisspelledOptionIsAnErrorThatSaysSo() throws IOException {
        JsonNode result = rename("{\"newName\": \"n\", \"experimentl\": true}", ", \"apply\": true");

        assertTrue(result.path("isError").asBoolean());
        assertTrue(result.path("structuredContent").isMissingNode());
        assertEquals(
                "arguments.options has no property experimentl",
                result.at("/content/0/text").asString());
        assertEquals(PROGRAM, program());
    }

    @Test
    void aFileOutsideTheWorkspaceIsAnError() throws IOException {
        Path outside = Files.writeString(Files.createTempFile("Outside", ".java"), PROGRAM);
        try {
            JsonNode result = call("rename", """
                    {"workspace": %s, "location": {"file": %s, "selectionPattern": "int (count)"}, \
                    "options": {"newName": "n", "experimental": true}, "apply": true}""".formatted(
                    json.writeValueAsString(workspace.toString()), json.writeValueAsString(outside.toString())));

            assertTrue(result.path("isError").asBoolean());
            assertTrue(result.at("/content/0/text").asString().contains("is not a .java file in the workspace"));
            assertEquals(PROGRAM, Files.readString(outside));
        } finally {
            Files.delete(outside);
        }
    }

    @Test
    void explainRefusalSaysWhatToDoNext() throws IOException {
        JsonNode result = call("explain_refusal", "{\"code\": \"pattern-ambiguous\"}");

        assertEquals("pattern-ambiguous", result.at("/structuredContent/code").asString());
        assertFalse(result.at("/structuredContent/nextSteps").isEmpty());
        assertTrue(call("explain_refusal", "{\"code\": \"no-such-code\"}")
                .at("/content/0/text")
                .asString()
                .contains("pattern-ambiguous"));
    }

    @Test
    void listRefactoringsNamesThemAsTheirToolsAreNamed() throws IOException {
        JsonNode refactorings = call("list_refactorings", "{}").at("/structuredContent/refactorings");

        assertEquals("extract_iife", refactorings.at("/1/name").asString());
    }

    @Test
    void listRefactoringsMarksThemExperimental() throws IOException {
        JsonNode first = call("list_refactorings", "{}").at("/structuredContent/refactorings/0");

        assertEquals("rename", first.path("name").asString());
        assertEquals("cursor", first.path("location").asString());
        assertTrue(first.path("experimental").asBoolean());
    }

    @Test
    void changeCommentTakesTheNewText() throws IOException {
        Files.writeString(workspace.resolve("Program.java"), "/* old */\n" + PROGRAM);

        JsonNode result = call("change_comment", """
                {"workspace": %s, "location": {"file": "Program.java", "selectionPattern": "(/\\\\* old \\\\*/)"}, \
                "options": {"newText": "// NOSONAR", "experimental": true}, \
                "apply": true}""".formatted(json.writeValueAsString(workspace.toString())));

        assertEquals("success", result.at("/structuredContent/status").asString(), result.toString());
        assertEquals(
                "tool-may-read-comment",
                result.at("/structuredContent/warnings/0/code").asString());
        assertEquals("// NOSONAR\n" + PROGRAM, program());
    }

    @Test
    void extractConstantReplacesTheAdditionalOccurrencesToo() throws IOException {
        Files.writeString(workspace.resolve("Program.java"), PROGRAM.replace("count * 2", "count * 2 + 2"));

        JsonNode result =
                call("extract_constant", """
                {"workspace": "%s", \
                 "location": {"file": "Program.java", "selectionPattern": "\\\\* (2)"}, \
                 "options": {"newName": "FACTOR", "experimental": true, \
                             "additionalOccurrences": [{"selectionPattern": "\\\\+ (2)"}]}, \
                 "apply": true}""".formatted(workspace.toString().replace("\\", "/")));

        assertEquals("success", result.at("/structuredContent/status").asString(), result.toString());
        assertTrue(Files.readString(workspace.resolve("Program.java")).contains("count * FACTOR + FACTOR"));
    }

    @Test
    void malformedRequestsGetErrorsAndTheServerGoesOn() throws IOException {
        assertEquals(-32700, send("{not json").at("/error/code").asInt());
        assertEquals(-32600, send("[]").at("/error/code").asInt());
        assertEquals(
                -32602,
                send("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}")
                        .at("/error/code")
                        .asInt());
        assertEquals(-32601, request("resources/list", "").at("/error/code").asInt());
        assertEquals(
                -32602,
                request("tools/call", "\"name\": \"no_such_tool\"")
                        .at("/error/code")
                        .asInt());
        JsonNode unsupported = send("""
                {"jsonrpc": "2.0", "id": "a", "method": "tools/list", "params": {"_meta": \
                {"io.modelcontextprotocol/protocolVersion": "1900-01-01"}}}""");
        assertEquals(-32022, unsupported.at("/error/code").asInt());
        assertEquals("a", unsupported.path("id").asString());
        assertFalse(request("tools/list", "").at("/result/tools").isEmpty());
    }
}
