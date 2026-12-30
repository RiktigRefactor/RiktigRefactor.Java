package io.github.riktigrefactor.java.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.riktigrefactor.java.Refactoring;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The suggested commit message (the specification's commit-message-generation.md). A {@code |} marks a position. */
class CommitMessageTests {
    private static final String ORDER = """
            public class Order {
                static int total(int price) {
                    int count = price * 4;
                    return count;
                }

                public static void main(String[] args) {
                    System.out.println(total(3));
                }
            }
            """;

    @TempDir
    Path workspace;

    @Test
    void theWholeMessage() throws IOException {
        write("Order.java", ORDER);

        assertEquals(
                """
                . r Rename `Order.total` -> `Order.sum`

                Behavior-preserving Rename.

                Refactor: rename java Order.java:2:16 {"newName":"sum"}
                Refactor-Tool: riktig-java unknown
                """, message("Order.java", "rename", "--at", at("Order.java", "int |total("), "--new-name", "sum"));
    }

    @Test
    void aWarningAboutCodeOutsideTheWorkspaceIsNamedAfterBehaviorPreserving() throws IOException {
        write("Order.java", ORDER.replace("static int total", "public static int total"));

        assertEquals(
                """
                . r Rename `Order.total` -> `Order.sum`

                Behavior-preserving Rename.
                Code outside the workspace may be affected: warned visible-outside-workspace.

                Refactor: rename java Order.java:2:23 {"newName":"sum"}
                Refactor-Tool: riktig-java unknown
                """, message("Order.java", "rename", "--at", at("Order.java", "int |total("), "--new-name", "sum"));
    }

    @Test
    void eachWarningCodeIsNamedOnceInAlphabeticalOrder() throws IOException {
        write("Order.java", """
                public class Order {
                    public int total() {
                        return "total".length() + "total".length();
                    }
                }
                """);
        write("Special.java", """
                public class Special extends Order {
                    @Override
                    public int total() {
                        return 1;
                    }
                }
                """);

        assertEquals(
                "Behavior may change: warned string-matches-name, visible-outside-workspace.",
                message("Order.java", "rename", "--at", at("Order.java", "int |total("), "--new-name", "sum")
                        .lines()
                        .toList()
                        .get(3));
    }

    @Test
    void anAllowOptionThatWasReliedOnTakesTheOutsideWarningIntoItsLine() throws IOException {
        write("Order.java", ORDER.replace("static int total", "public static int total"));
        write("beans.xml", "<bean class=\"Order\" init-method=\"total\"/>\n");

        assertEquals(
                "Behavior may change: relied on allowDynamicAccess; warned dynamic-access, visible-outside-workspace.",
                riskyMessage("Order.java", "int |total(", "sum")
                        .lines()
                        .toList()
                        .get(3));
    }

    @Test
    void aWarningAboutACommentLeavesTheRefactoringBehaviorPreserving() throws IOException {
        write("Order.java", """
                class Order {
                    int total() {
                        return 3;
                    }

                    /** See {@link #total(String)}. */
                    int twice() {
                        return total() * 2;
                    }
                }
                """);

        String message = message("Order.java", "rename", "--at", at("Order.java", "int |total("), "--new-name", "sum");

        assertTrue(
                message.startsWith(". r Rename `Order.total` -> `Order.sum`\n\nBehavior-preserving Rename."), message);
    }

    @Test
    void theJsonResultHasTheSameMessage() throws IOException {
        write("Order.java", ORDER.replace("static int total", "public static int total"));

        String json = run(
                        "Order.java",
                        "rename",
                        "--at",
                        at("Order.java", "int |total("),
                        "--new-name",
                        "sum",
                        "--commit-message",
                        "--json")
                .out();

        assertTrue(json.contains("\". r Rename `Order.total` -> `Order.sum`\""), json);
        assertTrue(
                json.contains(
                        "Behavior-preserving Rename.\\nCode outside the workspace may be affected: warned visible-outside-workspace."),
                json);
    }

    @Test
    void renameOfALocalNamesItsMethod() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Rename `Order.total.count` -> `Order.total.n`",
                "Rename",
                "rename",
                "--at",
                at("Order.java", "int |count"),
                "--new-name",
                "n");
    }

    @Test
    void cursorOnAUseNamesTheDefinition() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Rename `Order.total` -> `Order.sum`",
                "Rename",
                "rename",
                "--at",
                at("Order.java", "println(|total"),
                "--new-name",
                "sum");
    }

    @Test
    void cursorOnAUseInAnotherFileNamesTheDefinitionWithoutItsPackage() throws IOException {
        write("shop/Order.java", """
                package shop;

                public class Order {
                    public static int total() {
                        return 3;
                    }
                }
                """);
        write("app/Program.java", """
                package app;

                import shop.Order;

                public class Program {
                    public static void main(String[] args) {
                        System.out.println(Order.total());
                    }
                }
                """);

        assertEquals(
                ". r Rename `Order.total` -> `Order.sum`",
                subject(
                        "app/Program.java",
                        "rename",
                        "--at",
                        at("app/Program.java", "Order.|total"),
                        "--new-name",
                        "sum"));
    }

    @Test
    void nestedTypesAreNamedThroughTheirOuterTypes() throws IOException {
        write("Order.java", """
                public class Order {
                    static class Line {
                        static int price = 3;
                    }
                }
                """);

        assertSubject(
                "Rename `Order.Line.price` -> `Order.Line.cost`",
                "Rename",
                "rename",
                "--at",
                at("Order.java", "int |price"),
                "--new-name",
                "cost");
    }

    @Test
    void renameFromAConstructorRenamesTheType() throws IOException {
        write("Program.java", """
                public class Program {
                    static class Money {
                        Money() {}
                    }
                }
                """);

        assertSubject(
                "Rename `Program.Money` -> `Program.Cash`",
                "Rename",
                "rename",
                "--at",
                at("Program.java", "        |Money()"),
                "--new-name",
                "Cash");
    }

    @Test
    void aLocalOfAConstructorIsNamedThroughTheConstructor() throws IOException {
        write("Order.java", """
                public class Order {
                    Order() {
                        int count = 1;
                        System.out.println(count);
                    }
                }
                """);

        assertSubject(
                "Inline Variable `count` in `Order.Order`",
                "Inline Variable",
                "inline-variable",
                "--at",
                at("Order.java", "println(|count"));
    }

    private static final String COMMENTED = """
            // license

            package shop;

            // the type
            class Order {
                /** The price. */
                @Deprecated
                static int price = 3;

                // apart

                static int total() {
                    return price; // of one
                }

                static int sum = /* in the field */ 4;
                Runnable run = new Runnable() {
                    // in the anonymous class

                    public void run() {}
                };

                enum Size {
                    // small
                    S
                }
            }
            """;

    private String subjectOfRemoving(String comment) throws IOException {
        write("shop/Order.java", COMMENTED);
        return subject("shop/Order.java", "remove-comment", "--range", range("shop/Order.java", "|" + comment + "|"));
    }

    @Test
    void aCommentDirectlyAboveADeclarationIsNamedByIt() throws IOException {
        assertEquals(". c Remove Comment in `Order`", subjectOfRemoving("// the type"));
        assertEquals(". c Remove Comment in `Order.price`", subjectOfRemoving("/** The price. */"));
        assertEquals(". c Remove Comment in `Order.Size.S`", subjectOfRemoving("// small"));
    }

    @Test
    void anotherCommentIsNamedByTheInnermostDeclarationAroundIt() throws IOException {
        assertEquals(". c Remove Comment in `Order`", subjectOfRemoving("// apart"));
        assertEquals(". c Remove Comment in `Order.total`", subjectOfRemoving("// of one"));
        assertEquals(". c Remove Comment in `Order.sum`", subjectOfRemoving("/* in the field */"));
        assertEquals(". c Remove Comment in `Order.run`", subjectOfRemoving("// in the anonymous class"));
    }

    @Test
    void aCommentOutsideDeclarationsIsNamedByTheFile() throws IOException {
        assertEquals(". c Remove Comment in `shop/Order.java`", subjectOfRemoving("// license"));
    }

    @Test
    void aCommentThatAnotherToolMayReadKeepsThePrefix() throws IOException {
        write("Order.java", ORDER.replace("return count;", "return count; // old"));

        assertEquals(
                """
                . c Change Comment in `Order.total`

                Behavior-preserving Change Comment.
                Other tools may be affected: warned tool-may-read-comment.

                Refactor: change-comment java Order.java:4:23-4:29 {"newText":"// NOSONAR"}
                Refactor-Tool: riktig-java unknown
                """,
                message(
                        "Order.java",
                        "change-comment",
                        "--range",
                        range("Order.java", "|// old|"),
                        "--new-text",
                        "// NOSONAR"));
    }

    @Test
    void extractConstant() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Extract Constant `Order.FACTOR`",
                "Extract Constant",
                "extract-constant",
                "--range",
                range("Order.java", "price * |4|;"),
                "--new-name",
                "FACTOR");
    }

    @Test
    void extractVariable() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Extract Variable `x` in `Order.total`",
                "Extract Variable",
                "extract-variable",
                "--range",
                range("Order.java", "= |price * 4|;"),
                "--new-name",
                "x");
    }

    @Test
    void extractIife() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Extract IIFE in `Order.total`",
                "Extract IIFE",
                "extract-iife",
                "--range",
                range("Order.java", "= |price * 4|;"));
    }

    @Test
    void extractIifeInAFieldInitializerNamesTheType() throws IOException {
        write("Order.java", """
                public class Order {
                    static int price = 3;
                    static int total = price * 4;
                }
                """);

        assertSubject(
                "Extract IIFE in `Order`",
                "Extract IIFE",
                "extract-iife",
                "--range",
                range("Order.java", "= |price * 4|;"));
    }

    @Test
    void extractMethod() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Extract Method `Order.computeTax` from `Order.total`",
                "Extract Method",
                "extract-method",
                "--range",
                range("Order.java", "= |price * 4|;"),
                "--new-name",
                "computeTax");
    }

    @Test
    void aSelectionThatStartsWithALocalClassIsNotNamedInThatClass() throws IOException {
        write("Order.java", """
                public class Order {
                    static void total() {
                        class Line {}
                        System.out.println(new Line());
                    }
                }
                """);

        assertSubject(
                "Extract Method `Order.print` from `Order.total`",
                "Extract Method",
                "extract-method",
                "--range",
                at("Order.java", "|class Line") + "-" + at("Order.java", "new Line());|"),
                "--new-name",
                "print");
    }

    @Test
    void extractObjectFromArguments() throws IOException {
        write("Order.java", """
                public class Order {
                    static int add(int amount, int cents) {
                        return amount * 100 + cents;
                    }

                    public static void main(String[] args) {
                        System.out.println(add(1, 2));
                    }
                }
                """);

        assertSubject(
                "Extract Object `Money` from Arguments of `Order.add`",
                "Extract Object from Arguments",
                "extract-object-from-arguments",
                "--at",
                at("Order.java", "int |add"),
                "--parameters",
                "amount,cents",
                "--type-name",
                "Money",
                "--parameter-name",
                "money");
    }

    @Test
    void inlineFunction() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total(int price) {
                        return price * 4;
                    }

                    public static void main(String[] args) {
                        int all = total(3);
                    }
                }
                """);

        assertSubject(
                "Inline Function `Order.total`",
                "Inline Function",
                "inline-function",
                "--at",
                at("Order.java", "all = |total"));
    }

    @Test
    void makeMethodStatic() throws IOException {
        write("Order.java", """
                public class Order {
                    private int total() {
                        return 3;
                    }
                }
                """);

        assertSubject(
                "Make Static `Order.total`",
                "Make Method Static",
                "make-method-static",
                "--at",
                at("Order.java", "int |total"));
    }

    @Test
    void convertToInstanceMethodNamesTheReceiversType() throws IOException {
        write("Order.java", """
                public class Order {
                    int price = 3;
                }
                """);
        write("Pricing.java", """
                public class Pricing {
                    static int total(Order order) {
                        return order.price;
                    }
                }
                """);

        assertEquals(
                ". r Make Instance `Pricing.total` on `Order`",
                subject(
                        "Pricing.java",
                        "convert-to-instance-method",
                        "--at",
                        at("Pricing.java", "int |total"),
                        "--receiver",
                        "order"));
    }

    @Test
    void moveStaticMember() throws IOException {
        write("Order.java", """
                package shop;

                public class Order {
                    static int tax = 3;
                }
                """);
        write("Pricing.java", """
                package shop;

                public class Pricing {
                }
                """);

        assertSubject(
                "Move `Order.tax` -> `Pricing.tax`",
                "Move Static Member",
                "move-static-member",
                "--at",
                at("Order.java", "int |tax"),
                "--target",
                "shop.Pricing");
    }

    @Test
    void moveBetweenTypesOfTheSameNameNamesTheirPackages() throws IOException {
        write("shop/Order.java", """
                package shop;

                public class Order {
                    public static int tax = 3;
                }
                """);
        write("billing/Order.java", """
                package billing;

                public class Order {
                }
                """);

        assertEquals(
                ". r Move `shop.Order.tax` -> `billing.Order.tax`",
                subject(
                        "shop/Order.java",
                        "move-static-member",
                        "--at",
                        at("shop/Order.java", "int |tax"),
                        "--target",
                        "billing.Order"));
    }

    @Test
    void replaceDuplicateMethod() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total() {
                        return 3;
                    }

                    static int sum() {
                        return 3;
                    }
                }
                """);

        assertSubject(
                "Replace Duplicate `Order.sum` with `Order.total`",
                "Replace Duplicate Method",
                "replace-duplicate-method",
                "--at",
                at("Order.java", "int |total"),
                "--duplicate-at",
                at("Order.java", "int |sum"));
    }

    @Test
    void replaceParameterWithValue() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total(int price, int rate) {
                        return price * rate;
                    }

                    public static void main(String[] args) {
                        System.out.println(total(3, 2));
                    }
                }
                """);

        assertSubject(
                "Replace Parameter `rate` of `Order.total` with Value",
                "Replace Parameter with Value",
                "replace-parameter-with-value",
                "--at",
                at("Order.java", "price * |rate"));
    }

    @Test
    void returnFromEachBranch() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total(boolean big) {
                        int result;
                        if (big) {
                            result = 2;
                        } else {
                            result = 1;
                        }
                        return result;
                    }
                }
                """);

        assertSubject(
                "Return from Each Branch in `Order.total`",
                "Return from Each Branch",
                "return-from-each-branch",
                "--at",
                at("Order.java", "|if (big)"));
    }

    @Test
    void unrollLoop() throws IOException {
        write("Order.java", """
                public class Order {
                    static void total() {
                        for (int i = 0; i < 2; i++) {
                            System.out.println(i);
                        }
                    }
                }
                """);

        assertSubject("Unroll Loop in `Order.total`", "Unroll Loop", "unroll-loop", "--at", at("Order.java", "|for ("));
    }

    @Test
    void inlineVariable() throws IOException {
        write("Order.java", """
                public class Order {
                    static void total() {
                        int x = 1;
                        System.out.println(x);
                    }
                }
                """);

        assertSubject(
                "Inline Variable `x` in `Order.total`",
                "Inline Variable",
                "inline-variable",
                "--at",
                at("Order.java", "int |x"));
    }

    @Test
    void removeDeadAssignment() throws IOException {
        write("Order.java", """
                public class Order {
                    static void total() {
                        int x = 1;
                    }
                }
                """);

        assertSubject(
                "Remove Dead Assignment `x` in `Order.total`",
                "Remove Dead Assignment",
                "remove-dead-assignment",
                "--at",
                at("Order.java", "x = |1"));
    }

    @Test
    void removeUnusedImportNamesItAsImported() throws IOException {
        write("Order.java", """
                import java.util.*;

                public class Order {}
                """);

        assertSubject(
                "Remove Unused Import `java.util.*`",
                "Remove Unused Import",
                "remove-unused-import",
                "--at",
                at("Order.java", "|import"));
    }

    @Test
    void introduceGuardClause() throws IOException {
        write("Order.java", """
                public class Order {
                    static void total(boolean big) {
                        if (big) {
                            System.out.println();
                        }
                    }
                }
                """);

        assertSubject(
                "Introduce Guard Clause in `Order.total`",
                "Introduce Guard Clause",
                "introduce-guard-clause",
                "--at",
                at("Order.java", "|if (big)"));
    }

    @Test
    void trailerWithoutOptionsEndsAtTheCursor() throws IOException {
        write("Order.java", ORDER);

        assertEquals(
                "Refactor: inline-variable java Order.java:3:13",
                trailer("Order.java", "inline-variable", "--at", at("Order.java", "int |count")));
    }

    @Test
    void trailerHasTheWholeSelectionOfARange() throws IOException {
        write("Order.java", ORDER);

        assertEquals(
                "Refactor: extract-method java Order.java:3:21-3:30 {\"newName\":\"fourTimes\"}",
                trailer(
                        "Order.java",
                        "extract-method",
                        "--range",
                        range("Order.java", "= |price * 4|;"),
                        "--new-name",
                        "fourTimes"));
    }

    @Test
    void trailerSortsSeveralOptions() throws IOException {
        write("Order.java", """
                public class Order {
                    static int add(int amount, int cents) {
                        return amount * 100 + cents;
                    }
                }
                """);

        assertEquals(
                "Refactor: extract-object-from-arguments java Order.java:2:16 "
                        + "{\"parameterName\":\"money\",\"parameters\":[\"amount\",\"cents\"],\"typeName\":\"Money\"}",
                trailer(
                        "Order.java",
                        "extract-object-from-arguments",
                        "--at",
                        at("Order.java", "int |add"),
                        "--type-name",
                        "Money",
                        "--parameters",
                        "amount,cents",
                        "--parameter-name",
                        "money"));
    }

    @Test
    void anAllowOptionThatWasNotNeededChangesOnlyTheTrailer() throws IOException {
        write("Order.java", ORDER);

        assertEquals(
                """
                . r Rename `Order.total` -> `Order.sum`

                Behavior-preserving Rename.

                Refactor: rename java Order.java:2:16 {"allowDynamicAccess":true,"newName":"sum"}
                Refactor-Tool: riktig-java unknown
                """,
                message(
                        "Order.java",
                        "rename",
                        "--at",
                        at("Order.java", "int |total("),
                        "--new-name",
                        "sum",
                        "--allow-dynamic-access"));
    }

    @Test
    void aRenameThatReliedOnAllowDynamicAccessMayChangeBehavior() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total() {
                        return 3;
                    }

                    public static void main(String[] args) throws Exception {
                        Order.class.getDeclaredMethod("total").invoke(null);
                    }
                }
                """);

        assertEquals("""
                ! r Rename `Order.total` -> `Order.sum`

                Rename.
                Behavior may change: relied on allowDynamicAccess; warned dynamic-access, string-matches-name.

                Refactor: rename java Order.java:2:16 {"allowDynamicAccess":true,"newName":"sum"}
                Refactor-Tool: riktig-java unknown
                """, riskyMessage("Order.java", "int |total(", "sum"));
    }

    @Test
    void allowDynamicAccessIsReliedOnForAFileThatIsNotJavaToo() throws IOException {
        write("Order.java", ORDER);
        write("beans.xml", "<bean class=\"Order\" init-method=\"total\"/>\n");

        assertEquals(
                "Behavior may change: relied on allowDynamicAccess; warned dynamic-access.",
                riskyMessage("Order.java", "int |total(", "sum")
                        .lines()
                        .toList()
                        .get(3));
    }

    @Test
    void allowCallerInfoChangesIsNeverReliedOn() throws IOException {
        write("Order.java", ORDER);

        assertSubject(
                "Inline Variable `count` in `Order.total`",
                "Inline Variable",
                "inline-variable",
                "--at",
                at("Order.java", "int |count"),
                "--allow-caller-info-changes");
    }

    /** A new {@code allow…} option needs tests of a result that needs it, and of one that does not. */
    @Test
    void everyAllowOptionHasTests() {
        assertEquals(
                Set.of("allowCallerInfoChanges", "allowDynamicAccess"),
                Stream.of(Refactoring.values())
                        .flatMap(refactoring -> refactoring.options().stream())
                        .map(Refactoring.Option::name)
                        .filter(name -> name.startsWith("allow"))
                        .collect(Collectors.toSet()));
    }

    @Test
    void trailerKeepsNonAsciiCharactersAsTheyAre() throws IOException {
        write("Order.java", ORDER);

        assertEquals(
                "Refactor: rename java Order.java:2:16 {\"newName\":\"summé\"}",
                trailer("Order.java", "rename", "--at", at("Order.java", "int |total("), "--new-name", "summé"));
    }

    @Test
    void trailerHasTheMethodToKeepAsAnObjectOnOneLine() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total() {
                        return 3;
                    }

                    static int sum() {
                        return 3;
                    }
                }
                """);

        assertEquals(
                "Refactor: replace-duplicate-method java Order.java:6:16 "
                        + "{\"keep\":{\"file\":\"Order.java\",\"selectionPattern\":\"int (total)\\\\(\\\\) \\\\{\\n\"}}",
                trailer(
                        "Order.java",
                        "replace-duplicate-method",
                        "--at",
                        at("Order.java", "int |sum"),
                        "--keep-file",
                        workspace.resolve("Order.java").toString(),
                        "--keep-selection-pattern",
                        "int (total)\\(\\) \\{\n"));
    }

    @Test
    void trailerHasTheOtherOccurrences() throws IOException {
        write("Order.java", """
                public class Order {
                    static int total = 12;
                    static int sum = 12;
                }
                """);

        assertEquals(
                "Refactor: extract-constant java Order.java:2:24-2:26 "
                        + "{\"additionalOccurrences\":[{\"end\":{\"column\":24,\"line\":3},"
                        + "\"start\":{\"column\":22,\"line\":3}}],\"newName\":\"SIZE\"}",
                trailer(
                        "Order.java",
                        "extract-constant",
                        "--range",
                        range("Order.java", "total = |12|;"),
                        "--new-name",
                        "SIZE",
                        "--also",
                        range("Order.java", "sum = |12|;")));
    }

    @Test
    void aRefusalIsPrintedWithoutAMessage() throws IOException {
        write("Order.java", ORDER);

        Result result = run("Order.java", "rename", "--at", "1:1", "--new-name", "x", "--commit-message");

        assertEquals("""
                Refused (no-symbol): There is no renameable symbol at the cursor.
                Suggestion: Put the cursor on the name of a declaration or a reference to one.
                """, result.out().replace("\r\n", "\n"));
    }

    private record Result(int exitCode, String out) {}

    private void write(String file, String text) throws IOException {
        Path path = workspace.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }

    private Result run(String file, String command, String... options) {
        List<String> args = new ArrayList<>(
                List.of(command, "--experimental", "--workspace", workspace.toString(), "--file", file));
        args.addAll(List.of(options));
        var out = new ByteArrayOutputStream();
        var printed = new PrintStream(out, true, StandardCharsets.UTF_8);
        int exitCode = Main.run(args.toArray(String[]::new), printed, printed);
        return new Result(exitCode, out.toString(StandardCharsets.UTF_8));
    }

    /** The message printed after the diff. */
    private String message(String file, String command, String... options) {
        List<String> withMessage = new ArrayList<>(List.of(options));
        withMessage.add("--commit-message");
        Result result = run(file, command, withMessage.toArray(String[]::new));
        String out = result.out().replace("\r\n", "\n");
        assertEquals(0, result.exitCode(), out);
        Matcher message = Pattern.compile("(?m)^[.!] [rc] ").matcher(out);
        assertTrue(message.find(), out);
        return out.substring(message.start());
    }

    /** The message of a rename with {@code --allow-dynamic-access} that may change behavior. */
    private String riskyMessage(String file, String marked, String newName) throws IOException {
        String out = run(
                        file,
                        "rename",
                        "--at",
                        at(file, marked),
                        "--new-name",
                        newName,
                        "--allow-dynamic-access",
                        "--commit-message")
                .out()
                .replace("\r\n", "\n");
        return out.substring(out.indexOf("! r "));
    }

    private String trailer(String file, String command, String... options) {
        return message(file, command, options)
                .lines()
                .filter(line -> line.startsWith("Refactor: "))
                .findFirst()
                .orElseThrow();
    }

    private String subject(String file, String command, String... options) {
        return message(file, command, options).lines().findFirst().orElseThrow();
    }

    /** For a workspace whose refactored file is Order.java, or else Program.java. */
    private void assertSubject(String subject, String refactoring, String command, String... options) {
        String file = Files.exists(workspace.resolve("Order.java")) ? "Order.java" : "Program.java";
        String[] lines = message(file, command, options).split("\n");
        assertEquals(lines[0].startsWith(". r "), lines[2].startsWith("Behavior-preserving "), lines[0]);
        assertEquals(subject, lines[0].substring(". r ".length()));
        assertEquals(refactoring + ".", lines[2].replaceFirst("^Behavior-preserving ", ""));
    }

    /** {@code "int |total"} is the LINE:COLUMN of the {@code t}. */
    private String at(String file, String marked) throws IOException {
        String text = Files.readString(workspace.resolve(file));
        int found = text.indexOf(marked.replace("|", ""));
        String before = text.substring(0, found + marked.indexOf('|'));
        return before.split("\n", -1).length + ":" + (before.length() - before.lastIndexOf('\n'));
    }

    /** {@code "= |3 * 4|;"} is the range of {@code 3 * 4}. */
    private String range(String file, String marked) throws IOException {
        int second = marked.lastIndexOf('|');
        String start = marked.substring(0, second) + marked.substring(second + 1);
        int first = marked.indexOf('|');
        String end = marked.substring(0, first) + marked.substring(first + 1);
        return at(file, start) + "-" + at(file, end);
    }
}
