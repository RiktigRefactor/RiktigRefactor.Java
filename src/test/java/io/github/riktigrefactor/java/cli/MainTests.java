package io.github.riktigrefactor.java.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class MainTests {
    private static final String PROGRAM = """
            public class Program {
                public static void main(String[] args) {
                    int price = 3;
                    int total = price * 4;
                    System.out.println(total);
                }
            }
            """;

    @TempDir
    Path workspace;

    private record Result(int exitCode, String out, String err) {}

    private Result run(String... args) throws IOException {
        Files.writeString(workspace.resolve("Program.java"), PROGRAM);
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();
        int exitCode = Main.run(
                args,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Result(exitCode, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private Result changeTheTotal(String newText, String stdin) throws IOException {
        InputStream before = System.in;
        System.setIn(new ByteArrayInputStream(stdin.getBytes(StandardCharsets.ISO_8859_1)));
        try {
            return run(
                    "change-comment",
                    "--experimental",
                    "--workspace",
                    workspace.toString(),
                    "--file",
                    "Commented.java",
                    "--selection-pattern",
                    "(// old)",
                    "--new-text",
                    newText,
                    "--apply");
        } finally {
            System.setIn(before);
        }
    }

    private Path writeCommented() throws IOException {
        return Files.writeString(
                workspace.resolve("Commented.java"), "class Commented {\n    // old\n    int total;\n}\n");
    }

    @Test
    void theNewCommentIsAnArgument() throws IOException {
        Path file = writeCommented();

        Result result = changeTheTotal("// new", "// not read");

        assertEquals(0, result.exitCode(), result.err());
        assertEquals("class Commented {\n    // new\n    int total;\n}\n", Files.readString(file));
    }

    @Test
    void theNewCommentIsReadFromStdinAsUtf8() throws IOException {
        Path file = writeCommented();

        // The bytes of an e with an acute accent.
        Result result = changeTheTotal("-", "// new\n// caf\u00c3\u00a9\n");

        assertEquals(0, result.exitCode(), result.err());
        assertEquals("class Commented {\n    // new\n    // caf\u00e9\n    int total;\n}\n", Files.readString(file));
    }

    @Test
    void textOnStdinThatIsNotUtf8IsAnError() throws IOException {
        writeCommented();

        Result result = changeTheTotal("-", "// caf\u00e9");

        assertEquals(2, result.exitCode());
        assertEquals("The text on stdin is not UTF-8\n", result.err().replace("\r\n", "\n"));
    }

    @Test
    void changeCommentWithoutNewTextIsAnError() throws IOException {
        writeCommented();

        Result result = run(
                "change-comment",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Commented.java",
                "--selection-pattern",
                "(// old)");

        assertEquals(2, result.exitCode());
        assertTrue(result.err().startsWith("Missing --new-text\n"), result.err());
    }

    @Test
    void skillPrintsTheSkillMarkdown() throws IOException {
        Result result = run("skill");
        assertEquals(0, result.exitCode(), result.err());
        assertTrue(result.out().startsWith("---\nname: riktig-java\ndescription: "), result.out());
        assertTrue(result.out().contains("\n# riktig-java\n"), result.out());
    }

    @Test
    void installPrintsInstructionsToInstallAStubSkillThatRunsTheSkillCommand() throws IOException {
        Result result = run("install");
        assertEquals(0, result.exitCode(), result.err());
        assertEquals("""
                # Install the riktig-java skill

                1. Ask the user: install it for this directory only, or globally?
                1. Install a skill named `riktig-java`, the way you (the AI agent) do it.
                   Use everything below the line as its contents.

                ---

                ---
                name: riktig-java
                description: Use when renaming, extracting, inlining, or moving Java code. riktig-java makes behavior-preserving refactorings, or refuses.
                ---

                Run `riktig-java skill` and follow what it prints.
                """, result.out().replace("\r\n", "\n"));
    }

    @Test
    void helpTellsAiAgentsToRunTheSkillCommand() throws IOException {
        Result result = run("--help");
        assertEquals(0, result.exitCode(), result.err());
        assertTrue(result.out().endsWith("AI agents: run `riktig-java skill` for instructions on using this tool.\n"));
    }

    @Test
    void renamePrintsADiff() throws IOException {
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Program.java",
                "--at",
                "3:13",
                "--new-name",
                "cost");
        assertEquals(0, result.exitCode(), result.err());
        assertEquals("""
                --- a/Program.java
                +++ b/Program.java
                @@ -3,2 +3,2 @@
                -        int price = 3;
                -        int total = price * 4;
                +        int cost = 3;
                +        int total = cost * 4;
                """, result.out());
    }

    @Test
    void renameApplyWritesTheFile() throws IOException {
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Program.java",
                "--at",
                "3:13",
                "--new-name",
                "cost",
                "--apply");
        assertEquals(0, result.exitCode(), result.err());
        assertTrue(Files.readString(workspace.resolve("Program.java")).contains("int total = cost * 4;"));
    }

    @Test
    void extractIifeJsonFollowsTheProtocol() throws IOException {
        Result result = run(
                "extract-iife",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Program.java",
                "--range",
                "4:21-4:30",
                "--json",
                "--commit-message");
        assertEquals(0, result.exitCode(), result.err());
        JsonNode json = new ObjectMapper().readTree(result.out());
        assertEquals("success", json.get("status").asString());
        assertEquals("Program.java", json.at("/edits/0/file").asString());
        assertEquals(4, json.at("/edits/0/start/line").asInt());
        assertEquals(21, json.at("/edits/0/start/column").asInt());
        assertEquals(
                "((java.util.function.IntUnaryOperator) (priceArg) -> ",
                json.at("/edits/0/newText").asString());
        assertTrue(json.at("/commit/subject").asString().startsWith(". r "));
    }

    @Test
    void jsonHasNoCommitUnlessTheMessageIsAskedFor() throws IOException {
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Program.java",
                "--at",
                "3:13",
                "--new-name",
                "cost",
                "--json");
        assertEquals(0, result.exitCode(), result.err());
        assertFalse(new ObjectMapper().readTree(result.out()).has("commit"), result.out());
    }

    @Test
    void extractMethodPrintsADiff() throws IOException {
        Result result = run(
                "extract-method",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Program.java",
                "--range",
                "4:21-4:30",
                "--new-name",
                "fourTimes");
        assertEquals(0, result.exitCode(), result.err());
        assertEquals("""
                --- a/Program.java
                +++ b/Program.java
                @@ -4,1 +4,1 @@
                -        int total = price * 4;
                +        int total = fourTimes(price);
                @@ -6,1 +6,5 @@
                -    }
                +    }
                +
                +    private static int fourTimes(int price) {
                +        return price * 4;
                +    }
                """, result.out());
    }

    @Test
    void refusalExitsWithOneAndExplains() throws IOException {
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Program.java",
                "--at",
                "3:13",
                "--new-name",
                "total",
                "--json");
        assertEquals(1, result.exitCode());
        JsonNode json = new ObjectMapper().readTree(result.out());
        assertEquals("refused", json.get("status").asString());
        assertEquals("conflicting-declaration", json.at("/reasons/0/code").asString());
    }

    @Test
    void unknownFileIsAnError() throws IOException {
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Missing.java",
                "--at",
                "1:1",
                "--new-name",
                "x");
        assertEquals(2, result.exitCode());
        assertTrue(result.err().contains("Missing.java"));
    }

    @Test
    void aRefactoringWithoutExperimentalIsRefusedBeforeTheWorkspaceIsRead() throws IOException {
        Result result = run(
                "rename", "--workspace", workspace.resolve("nowhere").toString(), "--file", "Program.java", "--json");
        assertEquals(1, result.exitCode(), result.err());
        JsonNode json = new ObjectMapper().readTree(result.out());
        assertEquals("experimental-refactoring", json.at("/reasons/0/code").asString());
        assertTrue(json.at("/reasons/0/suggestion").asString().contains("--experimental"));
    }

    @Test
    void replaceDuplicateMethodDeletesTheMethodAtTheCursor() throws IOException {
        assertDeletesTwin("--at", "6:16", "--keep-at", "2:16");
    }

    @Test
    void replaceDuplicateMethodStillTakesDuplicateAt() throws IOException {
        assertDeletesTwin("--at", "2:16", "--duplicate-at", "6:16");
    }

    private void assertDeletesTwin(String... positions) throws IOException {
        Files.writeString(workspace.resolve("Twins.java"), """
                class Twins {
                    static int kept() {
                        return 1;
                    }

                    static int twin() {
                        return 1;
                    }
                }
                """);
        List<String> args = new ArrayList<>(List.of(
                "replace-duplicate-method",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Twins.java"));
        args.addAll(List.of(positions));
        Result result = run(args.toArray(String[]::new));
        assertEquals(0, result.exitCode(), result.out() + result.err());
        assertTrue(result.out().contains("-    static int twin() {"), result.out());
    }

    @Test
    void renameWithAllowDynamicAccessWarnsInsteadOfRefusing() throws IOException {
        Files.writeString(workspace.resolve("Reflective.java"), """
                class Reflective {
                    static void twice() {}

                    static Object find() throws Exception {
                        return Reflective.class.getDeclaredMethod("twice");
                    }
                }
                """);
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Reflective.java",
                "--at",
                "2:17",
                "--new-name",
                "doubled",
                "--allow-dynamic-access");
        assertEquals(0, result.exitCode(), result.out() + result.err());
        assertTrue(result.out().contains("Warning (dynamic-access)"), result.out());
    }

    @Test
    void anApplyThatMustNotBeWrittenExitsWithTwoAndPrintsNoResult(@TempDir Path outside) throws IOException {
        Path target = Files.writeString(outside.resolve("Caller.java"), "class Caller { int price; }\n");
        Files.createSymbolicLink(workspace.resolve("Caller.java"), target);
        Result result = run(
                "rename",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Caller.java",
                "--selection-pattern",
                "int (price)",
                "--new-name",
                "cost",
                "--apply",
                "--json");

        assertEquals(2, result.exitCode(), result.out());
        assertTrue(result.err().contains("Caller.java"), result.err());
        assertEquals("", result.out());
        assertEquals("class Caller { int price; }\n", Files.readString(target));
    }

    @Test
    void extractObjectFromArgumentsNamesTheParameterAfterTheType() throws IOException {
        Files.writeString(workspace.resolve("Area.java"), """
                class Area {
                    static int of(int width, int height) {
                        return width * height;
                    }
                }
                """);
        Result result = run(
                "extract-object-from-arguments",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Area.java",
                "--at",
                "2:16",
                "--parameters",
                "width,height",
                "--type-name",
                "BoxSize");

        assertEquals(0, result.exitCode(), result.out() + result.err());
        assertTrue(result.out().contains("static int of(BoxSize boxSize)"), result.out());
    }

    @Test
    void extractConstantTakesMoreOccurrencesByRangeAndByPattern() throws IOException {
        Result result = runOnTwos("--also", "3:22-3:23", "--also-selection-pattern", "int third = (2);");

        assertEquals(0, result.exitCode(), result.out() + result.err());
        assertTrue(result.out().contains("+        int first = TWO;"), result.out());
        assertTrue(result.out().contains("+        int second = TWO;"), result.out());
        assertTrue(result.out().contains("+        int third = TWO;"), result.out());
    }

    @Test
    void alsoMayBeRepeated() throws IOException {
        Result result = runOnTwos("--also", "3:22-3:23", "--also", "4:21-4:22");

        assertEquals(0, result.exitCode(), result.out() + result.err());
        assertTrue(result.out().contains("+        int third = TWO;"), result.out());
    }

    private Result runOnTwos(String... also) throws IOException {
        Files.writeString(workspace.resolve("Twos.java"), """
                class Twos {
                    static int sum() {
                        int second = 2;
                        int third = 2;
                        int first = 2;
                        return first + second + third;
                    }
                }
                """);
        List<String> args = new ArrayList<>(List.of(
                "extract-constant",
                "--experimental",
                "--workspace",
                workspace.toString(),
                "--file",
                "Twos.java",
                "--range",
                "5:21-5:22",
                "--new-name",
                "TWO"));
        args.addAll(List.of(also));
        return run(args.toArray(String[]::new));
    }

    @Test
    void aCommandPrintsItsOwnHelp() throws IOException {
        Result result = run("rename", "--help");
        assertEquals(0, result.exitCode(), result.err());
        assertTrue(result.out().startsWith("Usage:\n  riktig-java rename --experimental "), result.out());
        assertFalse(result.out().contains("extract-iife"), result.out());
    }

    @Test
    void doctorPrintsItsOwnHelp() throws IOException {
        assertTrue(run("doctor", "--help").out().contains("riktig-java doctor [--workspace DIR] [--json]"));
    }

    @Test
    void aValueThatLooksLikeHelpIsAValue() throws IOException {
        assertEquals(2, run("rename", "--new-name", "--help").exitCode());
    }

    @Test
    void extractVariableTakesItsNameAsTheOtherRefactoringsDo() throws IOException {
        Result result = run("extract-variable", "--experimental", "--name", "cost");
        assertEquals(2, result.exitCode(), result.out());
        assertTrue(result.err().startsWith("Unknown option of extract-variable: --name"), result.err());
    }

    @Test
    void whatTheToolSaysItselfFitsInEveryEncoding() throws IOException {
        for (String command : new String[] {"--help", "skill", "install", "report-issue"}) {
            String text = run(command).out();
            assertTrue(StandardCharsets.US_ASCII.newEncoder().canEncode(text), command);
        }
    }

    @Test
    void jsonIsWholeOnAStreamWithoutEveryCharacter() throws IOException {
        Files.writeString(workspace.resolve("Greeting.java"), "class Greeting { String gr\u00fc\u00dfe; }");
        var bytes = new ByteArrayOutputStream();

        Main.run(
                new String[] {
                    "rename",
                    "--experimental",
                    "--workspace",
                    workspace.toString(),
                    "--file",
                    "Greeting.java",
                    "--at",
                    "1:25",
                    "--new-name",
                    "text\u00fc",
                    "--json"
                },
                new PrintStream(bytes, true, StandardCharsets.US_ASCII),
                System.err);

        String json = bytes.toString(StandardCharsets.US_ASCII);
        assertEquals(
                "text\u00fc",
                new ObjectMapper().readTree(json).at("/edits/0/newText").asString(),
                json);
    }

    @Test
    void anUnknownOptionIsAUsageError() throws IOException {
        Result result = run("rename", "--experimental", "--new-nmae", "cost");
        assertEquals(2, result.exitCode(), result.out());
        assertTrue(result.err().startsWith("Unknown option of rename: --new-nmae"), result.err());
        assertEquals("", result.out());
    }

    @Test
    void explainRefusalPrintsTheMeaningAndNextSteps() throws IOException {
        Result result = run("explain-refusal", "pattern-ambiguous");
        assertEquals(0, result.exitCode(), result.err());
        assertTrue(result.out().startsWith("pattern-ambiguous: "), result.out());
        assertTrue(result.out().contains("Next steps:"), result.out());
    }

    @Test
    void reportIssuePrintsADraftIssueBody() {
        assertEquals("""
                <!--
                Report a problem with riktig-java 1.2.3 at
                https://github.com/RiktigRefactor/RiktigRefactor.Java/issues/new/choose
                or file this text with:
                gh issue create --repo RiktigRefactor/RiktigRefactor.Java --title "<one-line summary>" --body-file <this file>

                Before filing:
                - Cut the case down to a small standalone program that still shows the problem.
                - Leave out code you may not share.
                - AI agents: show the person the complete issue text, and file it only with their approval.
                -->

                ### What kind of problem

                <!-- Behavior change or wrong output, wrong or unhelpful refusal, or crash. -->

                ### Tool and environment

                riktig-java 1.2.3
                Windows 10.0.26300
                Java 25.0.1

                ### Command or request

                ### Minimal input

                ### What happened

                ### What you expected
                """, Main.issueDraft("1.2.3", "Windows 10.0.26300", "Java 25.0.1"));
    }

    @Test
    void reportIssueCommandPrintsTheDraftAndExitsWithSuccess() throws IOException {
        Result result = run("report-issue");
        assertEquals(0, result.exitCode(), result.err());
        assertTrue(result.out().startsWith("<!--\nReport a problem with riktig-java "), result.out());
        assertTrue(result.out().contains("### Tool and environment\n\nriktig-java "), result.out());
        assertEquals("", result.err());
    }
}
