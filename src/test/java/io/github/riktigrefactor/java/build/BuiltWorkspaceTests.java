package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.riktigrefactor.java.InputException;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.Refactorings;
import io.github.riktigrefactor.java.Refusal;
import io.github.riktigrefactor.java.Request;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.analysis.TextEdit;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Runs the real builds of the small projects in src/test/builds. */
@Timeout(value = 5, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class BuiltWorkspaceTests {
    private static final Path SAMPLES = Path.of("src/test/builds");

    @TempDir
    Path directory;

    private Path project;

    @BeforeEach
    void keepBuildsApart() {
        System.setProperty("riktig.cache", directory.resolve("cache").toString());
    }

    @AfterEach
    void useTheOwnCacheAgain() {
        System.clearProperty("riktig.cache");
    }

    @Test
    void renamesInMainAndTestCodeThatUsesALibrary() throws IOException, InputException {
        copy("maven-single");

        assertEquals(
                Map.of(
                        "src/main/java/shop/Order.java", "    public int sum(int count) {",
                        "src/test/java/shop/OrderTest.java", "        assertEquals(expected(), new Order(3).sum(2));"),
                changedLines(rename("src/main/java/shop/Order.java", "int (total)", "sum")));
    }

    @Test
    void buildsAgainOnlyWhenItMust() throws IOException, InputException {
        copy("maven-single");
        rename("src/main/java/shop/Order.java", "int (total)", "sum").apply();
        assertEquals(1, builds());

        rename("src/main/java/shop/Order.java", "int (sum)", "total");
        assertEquals(1, builds(), "after a change of Java code");

        replace("pom.xml", "<maven.compiler.release>17<", "<maven.compiler.release>21<");
        rename("src/main/java/shop/Order.java", "int (sum)", "total");
        assertEquals(2, builds(), "after a change of the build");
    }

    @Test
    void buildsAgainWhenAParentInTheLocalRepositoryIsASnapshot() throws IOException, InputException {
        copy("maven-single");
        useAParentFromTheLocalRepository("1-SNAPSHOT");

        rename("src/main/java/shop/Order.java", "int (total)", "sum");
        rename("src/main/java/shop/Order.java", "int (total)", "sum");

        assertEquals(2, builds());
    }

    @Test
    void buildsAgainWhenAParentInTheLocalRepositoryChanges() throws IOException, InputException {
        copy("maven-single");
        Path parent = useAParentFromTheLocalRepository("1");
        rename("src/main/java/shop/Order.java", "int (total)", "sum");
        rename("src/main/java/shop/Order.java", "int (total)", "sum");
        assertEquals(1, builds());

        Files.writeString(parent, Files.readString(parent) + "<!-- Installed again. -->\n");
        rename("src/main/java/shop/Order.java", "int (total)", "sum");
        assertEquals(2, builds());
    }

    @Test
    void aParentOutsideTheCopiedDirectoryIsRefused() throws IOException, InputException {
        copy("maven-single");
        useAParentFromTheLocalRepository("1");
        Path parent = project.resolveSibling("parent").resolve("pom.xml");
        Files.createDirectories(parent.getParent());
        Files.writeString(parent, "<project><artifactId>another</artifactId></project>");
        replace("pom.xml", "<relativePath/>", "<relativePath>../parent/pom.xml</relativePath>");
        rename("src/main/java/shop/Order.java", "int (total)", "sum");
        assertEquals(1, builds());

        Files.writeString(parent, "<project><artifactId>parent</artifactId></project>");
        Refusal refusal = refusal(rename("src/main/java/shop/Order.java", "int (total)", "sum"));

        assertEquals("input-has-errors", refusal.code());
        assertTrue(refusal.message().contains("which is outside"), refusal.message());
    }

    @Test
    void anIncludedBuildOutsideTheCopiedDirectoryIsRefused() throws IOException, InputException {
        copy("gradle");
        Files.createDirectories(project.resolveSibling("tools"));
        replace(
                "settings.gradle",
                "include 'model'",
                "if (file('../tools').exists()) includeBuild '../tools'\ninclude 'model'");

        Refusal refusal = refusal(rename("model/src/main/java/model/Item.java", "int (weight)", "mass"));

        assertEquals("input-has-errors", refusal.code());
        assertTrue(refusal.message().contains("which is outside"), refusal.message());
    }

    private Path useAParentFromTheLocalRepository(String version) throws IOException {
        Path repository = directory.resolve("repository");
        Path parent = repository.resolve("corp/parent/" + version + "/parent-" + version + ".pom");
        Files.createDirectories(parent.getParent());
        Files.writeString(parent, """
                <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>corp</groupId>
                  <artifactId>parent</artifactId>
                  <version>%s</version>
                  <packaging>pom</packaging>
                </project>
                """.formatted(version));
        replace("pom.xml", "<modelVersion>4.0.0</modelVersion>", """
                <modelVersion>4.0.0</modelVersion>
                  <parent>
                    <groupId>corp</groupId>
                    <artifactId>parent</artifactId>
                    <version>%s</version>
                    <relativePath/>
                  </parent>""".formatted(version));
        Files.createDirectories(project.resolve(".mvn"));
        Files.writeString(
                project.resolve(".mvn/maven.config"),
                "-Dmaven.repo.local=" + repository + "\n-Dmaven.repo.local.tail="
                        + Path.of(System.getProperty("user.home"), ".m2", "repository") + "\n");
        return parent;
    }

    @Test
    void writesNothingIntoTheProject() throws IOException, InputException {
        copy("maven-single");
        var before = files();

        rename("src/main/java/shop/Order.java", "int (total)", "sum");

        assertEquals(before, files());
    }

    @Test
    void aBuildThatUsesGitDoesNotChangeTheRepositoryOfTheProject() throws IOException, InputException {
        copy("maven-git");
        // The build gets no copy of this file, which must not look deleted.
        Files.createDirectories(project.resolve(".vscode"));
        Files.writeString(project.resolve(".vscode/settings.json"), "{}");
        Files.writeString(project.resolve(".gitignore"), "target/\n");
        Git.initialize(project);
        var before = Git.contents(project);

        assertEquals(
                2,
                changedLines(rename("src/main/java/shop/Order.java", "int (total)", "sum"))
                        .size());

        assertEquals(before, Git.contents(project));
        assertEquals("", builtFile("status.txt"));
        assertEquals("v1", builtFile("describe.txt").strip());
    }

    @Test
    void aCommitMattersOnlyToABuildThatReadsIt() throws IOException, InputException {
        for (String sample : List.of("maven-single", "maven-git")) {
            copy(sample);
            Git.initialize(project);
            rename("src/main/java/shop/Order.java", "int (total)", "sum");
            long builds = builds();

            Git.run(project, "commit", "--quiet", "--allow-empty", "--message=Second");
            rename("src/main/java/shop/Order.java", "int (total)", "sum");
            rename("src/main/java/shop/Order.java", "int (total)", "sum");

            assertEquals("maven-git".equals(sample) ? builds + 1 : builds, builds(), sample);
        }
    }

    private String builtFile(String name) throws IOException {
        try (var files = Files.walk(directory.resolve("cache"))) {
            return Files.readString(files.filter(file -> file.endsWith(Path.of("target", name)))
                    .findFirst()
                    .orElseThrow());
        }
    }

    @Test
    void saysWhatAFailedBuildSaid() throws IOException, InputException {
        copy("maven-single");
        replace("src/main/java/shop/Order.java", "return price", "return prise");

        Refusal refusal = refusal(rename("src/main/java/shop/Order.java", "int (total)", "sum"));

        assertEquals("input-has-errors", refusal.code());
        assertTrue(refusal.message().contains("cannot find symbol"), refusal.message());
    }

    @Test
    void aFileThatTheBuildDoesNotCompileIsRefused() throws IOException, InputException {
        copy("maven-single");

        Refusal refusal = refusal(rename("src/test/resources/samples/NotCompiled.java", "void (broken)", "whole"));

        assertEquals("input-has-errors", refusal.code());
        assertTrue(refusal.message().contains("does not compile this file"), refusal.message());
    }

    @Test
    void aFileThatIsNotCompiledCanNameWhatIsRenamed() throws IOException, InputException {
        copy("maven-single");
        Files.writeString(
                project.resolve("src/test/resources/samples/NotCompiled.java"),
                "class NotCompiled { int total = new Order(1).total(2); }");

        assertEquals(
                "dynamic-access",
                refusal(rename("src/main/java/shop/Order.java", "int (total)", "sum"))
                        .code());
    }

    @Test
    void aModuleThatTheBuildLeavesOutCanOverrideWhatIsRenamed() throws IOException, InputException {
        copy("maven-multi");
        Path heavy = project.resolve("extras/src/main/java/extras/Heavy.java");
        Files.createDirectories(heavy.getParent());
        Files.writeString(heavy.resolveSibling("Base.java"), "package extras; class Base extends model.Item {}");
        Files.writeString(heavy, "package extras; class Heavy extends Base { public int weight() { return 9; } }");

        Refusal refusal = refusal(rename("model/src/main/java/model/Item.java", "int (weight)", "mass"));

        assertEquals("dynamic-access", refusal.code());
        assertEquals("extras/src/main/java/extras/Heavy.java", refusal.file());
    }

    @Test
    void findsReferencesAndOverridesInEveryModule() throws IOException, InputException {
        copy("maven-multi");

        assertEquals(
                Map.of(
                        "app/src/main/java/app/Cart.java", "        return item.mass() * 2;",
                        "app/src/test/java/app/CartTest.java", "            public int mass() {",
                        "model/src/main/java/model/Item.java", "    public int mass() {"),
                changedLines(rename("model/src/main/java/model/Item.java", "int (weight)", "mass")));
    }

    @Test
    void readsGeneratedCodeButDoesNotEditIt() throws IOException, InputException {
        copy("maven-multi");

        assertEquals(
                "generated-code",
                refusal(rename("model/src/main/java/model/Limits.java", "int (LARGEST)", "BIGGEST"))
                        .code());
        assertEquals(
                Map.of(
                        "model/src/main/java/model/Item.java", "        return Limits.LOWEST + 2;",
                        "model/src/main/java/model/Limits.java", "    static final int LOWEST = 0;"),
                changedLines(rename("model/src/main/java/model/Limits.java", "int (SMALLEST)", "LOWEST")));
    }

    @Test
    void aModuleThatOtherModulesUseIsRefused() throws IOException, InputException {
        copy("maven-multi");

        assertUsedOutside("Maven", "model", "src/main/java/model/Item.java");
    }

    @Test
    void codeElsewhereInTheProjectThatTheBuildLeavesOutCountsForAModule() throws IOException, InputException {
        addModuleOfAnInactiveProfile();
        project = project.resolve("app");

        Refusal refusal = refusal(rename("src/main/java/app/Cart.java", "int (weight)", "mass"));

        assertEquals("dynamic-access", refusal.code());
        assertEquals("../extras/src/main/java/extras/Heavy.java", refusal.file());
    }

    @Test
    void aModuleOfAnInactiveProfileIsRefused() throws IOException, InputException {
        addModuleOfAnInactiveProfile();
        Path whole = project.toRealPath();
        project = project.resolve("extras");

        Refusal refusal = refusal(rename("src/main/java/extras/Heavy.java", "int (weight)", "mass"));

        assertEquals("input-has-errors", refusal.code());
        assertEquals(
                "The Maven build in " + whole + " does not compile the Java code of the workspace.", refusal.message());
    }

    /** A module that only a profile has, with a class that overrides {@code Cart.weight}. */
    private void addModuleOfAnInactiveProfile() throws IOException {
        copy("maven-multi");
        replace("pom.xml", "</project>", """
                  <profiles><profile><id>extras</id><modules><module>extras</module></modules></profile></profiles>
                </project>""");
        Path extras = project.resolve("extras");
        Files.createDirectories(extras.resolve("src/main/java/extras"));
        Files.writeString(extras.resolve("pom.xml"), """
                <project>
                  <modelVersion>4.0.0</modelVersion>
                  <parent><groupId>sample</groupId><artifactId>multi</artifactId><version>1.0</version></parent>
                  <artifactId>extras</artifactId>
                </project>
                """);
        Files.writeString(
                extras.resolve("src/main/java/extras/Heavy.java"),
                "package extras; class Heavy extends app.Cart { public int weight(model.Item item) { return 9; } }");
    }

    @Test
    void aGradleProjectThatOtherProjectsUseIsRefused() throws IOException {
        assumeTrue(System.getenv("CI") != null || gradleRunsOnThisJava(), "Gradle is not installed for this Java");
        copy("gradle");

        assertUsedOutside("Gradle", "model", "src/main/java/model/Item.java");
    }

    private void assertUsedOutside(String tool, String module, String file) throws IOException {
        Path whole = project.toRealPath();
        project = project.resolve(module);

        InputException error = assertThrows(InputException.class, () -> rename(file, "int (weight)", "mass"));

        assertEquals(
                "The " + tool + " build in " + whole + " also compiles code outside the workspace that uses it, whose"
                        + " uses would be missed. Use " + whole + " as the workspace.",
                error.getMessage());
    }

    @Test
    void theModulesAroundTheWorkspaceAreReadButNotEdited() throws IOException, InputException {
        copy("maven-multi");
        project = project.resolve("app");

        assertEquals(
                "generated-code",
                refusal(rename("src/main/java/app/Cart.java", "item\\.(weight)", "mass"))
                        .code());
        assertEquals(
                Map.of(
                        "src/main/java/app/Cart.java", "    public int mass(Item item) {",
                        "src/test/java/app/CartTest.java", "        assertEquals(10, new Cart().mass(heavy));"),
                changedLines(rename("src/main/java/app/Cart.java", "int (weight)", "mass")));
    }

    @Test
    void renamesInAModuleAndTheTestsThatPatchIt() throws IOException, InputException {
        copy("maven-module");

        assertEquals(
                Map.of(
                        "src/main/java/shop/Price.java", "    static int twice(int amount) {",
                        "src/test/java/shop/PriceTest.java", "        assertEquals(4, Price.twice(2));"),
                changedLines(rename("src/main/java/shop/Price.java", "int (doubled)", "twice")));
    }

    @Test
    void aServiceProviderIsFoundInAModuleOfAnotherPart() throws IOException, InputException {
        copy("maven-module");
        Files.writeString(
                project.resolve("src/main/java/module-info.java"),
                "module sample.shop { requires com.google.gson; exports shop; provides Runnable with shop.Task; }");
        Files.writeString(
                project.resolve("src/main/java/shop/Task.java"),
                "package shop;\n\npublic class Task implements Runnable {\n    public static Task create() {\n"
                        + "        return new Task();\n    }\n\n    public void run() {}\n}\n");

        assertEquals(
                "name-used-by-runtime",
                refusal(rename("src/main/java/shop/Task.java", "Task (create)", "provider"))
                        .code());
        changedLines(rename("src/main/java/shop/Task.java", "Task (create)", "make"));
    }

    @Test
    void refusesAChangeOfWhatAnAnnotationProcessorGenerates() throws IOException, InputException {
        copy("maven-processor");

        assertEquals(
                "generated-code",
                refusal(rename("src/main/java/zoo/Animal.java", "int (legs)", "feet"))
                        .code());
        assertEquals(
                Map.of("src/main/java/zoo/Animal.java", "    int couples() {"),
                changedLines(rename("src/main/java/zoo/Animal.java", "int (pairs)", "couples")));
    }

    private Refactorings.Result changeComment(String file, String pattern, String newText)
            throws IOException, InputException {
        return Refactorings.run(new Request(
                "change-comment",
                project.toString(),
                new Request.Location(file, null, null, pattern),
                Map.of("newText", newText, "experimental", true)));
    }

    /** The processor of Spring Boot writes the documentation of a field to a file that the program can read. */
    @Test
    void refusesAChangeOfACommentThatAnAnnotationProcessorReads() throws IOException, InputException {
        copy("maven-processor");
        replace("pom.xml", "<groupId>com.google.auto.value</groupId>", "<groupId>org.springframework.boot</groupId>");
        replace("pom.xml", "<artifactId>auto-value-annotations</artifactId>", "<artifactId>spring-boot</artifactId>");
        replace(
                "pom.xml",
                "<artifactId>auto-value</artifactId>",
                "<artifactId>spring-boot-configuration-processor</artifactId>");
        replace("pom.xml", "<version>1.11.1</version>", "<version>3.5.0</version>");
        String file = "src/main/java/zoo/Animal.java";
        write(file, """
                package zoo;

                import org.springframework.boot.context.properties.ConfigurationProperties;

                @ConfigurationProperties("animal")
                public class Animal {
                    /** How many it has. */
                    private int legs = 4; // as a cat

                    public int getLegs() {
                        return legs;
                    }

                    public void setLegs(int legs) {
                        this.legs = legs;
                    }
                }
                """);

        assertEquals(
                "generated-code",
                refusal(changeComment(file, "(/[*][*] How many it has. [*]/)", "/** How many. */"))
                        .code());
        assertEquals(
                Map.of(file, "    private int legs = 4; // as a dog"),
                changedLines(changeComment(file, "(// as a cat)", "// as a dog")));
    }

    @Test
    void changesACommentInAModuleButNotInAFileThatSaysItIsGenerated() throws IOException, InputException {
        copy("maven-multi");
        replace(
                "model/src/main/java/model/Item.java",
                "    public int weight() {",
                "    // old\n    public int weight() {");
        replace(
                "model/src/main/java/model/Limits.java",
                "package model;",
                "// Code generated by hand.\npackage model;");

        assertEquals(
                Map.of("model/src/main/java/model/Item.java", "    // new"),
                changedLines(changeComment("model/src/main/java/model/Item.java", "(// old)", "// new")));
        assertEquals(
                "generated-code",
                refusal(changeComment("model/src/main/java/model/Limits.java", "(// Code.*hand[.])", "// new"))
                        .code());
    }

    @Test
    void refusesANameWithWhichANewerJavaWouldMakeAMethodAnOverride() throws IOException, InputException {
        copy("maven-single");
        // List.getFirst is new in Java 21, and the project is compiled for Java 17.
        write("src/main/java/shop/Orders.java", """
                package shop;

                public class Orders extends java.util.ArrayList<Order> {
                    private static final long serialVersionUID = 1;

                    public Object cheapest() {
                        return null;
                    }

                    public Object getLast() {
                        return null;
                    }
                }
                """);

        Refusal added = refusal(rename("src/main/java/shop/Orders.java", "Object (cheapest)", "getFirst"));
        assertEquals("overriding-would-change", added.code());
        assertTrue(added.message().contains("getFirst"), added.message());
        Refusal removed = refusal(rename("src/main/java/shop/Orders.java", "Object (getLast)", "newest"));
        assertEquals("overriding-would-change", removed.code());
        assertTrue(removed.message().contains("getLast"), removed.message());
        changedLines(rename("src/main/java/shop/Orders.java", "Object (cheapest)", "leastExpensive"));
    }

    @Test
    void refusesANameThatTheEncodingOfTheBuildReadsInAnotherWay() throws IOException, InputException {
        copy("maven-single");
        replace("pom.xml", ">UTF-8</project.build.sourceEncoding>", ">ISO-8859-1</project.build.sourceEncoding>");

        Refusal refusal = refusal(rename("src/main/java/shop/Order.java", "int (total)", "größe"));

        assertEquals("input-has-errors", refusal.code());
        assertTrue(refusal.message().contains("ISO-8859-1"), refusal.message());
        changedLines(rename("src/main/java/shop/Order.java", "int (total)", "sum"));
    }

    @Test
    void refusesWhereTheChangeIsWrongInOnePart() throws IOException, InputException {
        copy("maven-multi");
        // The class is in the same package, but in a module that this one does not depend on.
        Path target = project.resolve("app/src/main/java/model/Extra.java");
        Files.createDirectories(target.getParent());
        Files.writeString(target, "package model;\n\nclass Extra {\n    static final int COUNT = 1;\n}\n");
        Refactorings.Result result = Refactorings.run(new Request(
                "move-static-member",
                project.toString(),
                new Request.Location("model/src/main/java/model/Limits.java", null, null, "int (SMALLEST)"),
                Map.of("target", "model.Extra", "experimental", true)));

        assertEquals("would-introduce-errors", refusal(result).code());
    }

    @Test
    void refusesToWriteWhatIsTooNewForThePartThatItIsIn() throws IOException, InputException {
        copy("maven-java8");

        assertEquals("would-introduce-errors", refusal(extractIife()).code());

        // Now the only part, so that nothing else asks for a newer Java.
        Files.delete(project.resolve("src/test/java/ParserSample.java"));
        assertEquals("would-introduce-errors", refusal(extractIife()).code());
    }

    /** The code can throw a checked exception, so it needs a local interface, which came with Java 16. */
    private Refactorings.Result extractIife() throws IOException, InputException {
        return Refactorings.run(new Request(
                "extract-iife",
                project.toString(),
                new Request.Location(
                        "src/main/java/Parser.java", new Request.Position(3, 9), new Request.Position(3, 23), null),
                Map.of("experimental", true)));
    }

    @Test
    void namesThatAFrameworkExpectsAreNoReasonToRefuse() throws IOException, InputException {
        copy("maven-module");
        replace(
                "src/main/java/shop/Price.java",
                "    static int doubled",
                "    private int cents;\n\n    @com.google.gson.annotations.Expose\n    private int pounds;\n\n"
                        + "    int cents() {\n        return cents + pounds;\n    }\n\n    static int doubled");

        assertEquals(List.of(), warnings(rename("src/main/java/shop/Price.java", "int (cents);", "pennies")));
        assertEquals(
                List.of("framework-may-use"),
                warnings(rename("src/main/java/shop/Price.java", "int (pounds);", "quids")));
        assertEquals(List.of(), warnings(rename("src/test/java/shop/PriceTest.java", "@Test\\s+void (\\w+)", "works")));
    }

    @Test
    void aTestThatIsMadeStaticGivesAWarning() throws IOException, InputException {
        copy("maven-single");

        assertEquals(
                List.of("framework-may-use"),
                warnings(Refactorings.run(new Request(
                        "make-method-static",
                        project.toString(),
                        new Request.Location("src/test/java/shop/OrderTest.java", null, null, "void (multiplies)"),
                        Map.of("experimental", true)))));
    }

    private Refactorings.Result onHelper(String refactoring, String code, String pattern, Map<String, Object> options)
            throws IOException, InputException {
        copy("maven-single");
        Files.writeString(
                project.resolve("src/test/java/shop/Helper.java"),
                "package shop;\n\nimport java.nio.file.Path;\nimport org.jspecify.annotations.Nullable;\n"
                        + "import org.junit.jupiter.api.io.TempDir;\n\nclass Helper {\n" + code + "}\n");
        return Refactorings.run(new Request(
                refactoring,
                project.toString(),
                new Request.Location("src/test/java/shop/Helper.java", null, null, pattern),
                options));
    }

    private static String helperAfter(Refactorings.Result result) {
        assertInstanceOf(
                Outcome.Success.class, result.outcome(), result.outcome().toString());
        return TextEdit.apply(result.workspace().sources(), ((Outcome.Success) result.outcome()).edits())
                .get("src/test/java/shop/Helper.java");
    }

    @Test
    void aParameterThatAFrameworkAnnotatesBecomesALocalWithoutWhatALocalCantHave() throws IOException, InputException {
        Refactorings.Result result = onHelper(
                "replace-parameter-with-value",
                "    static int size(@TempDir final @Nullable Path path, int count) {\n        return count;\n    }\n\n"
                        + "    static int all() {\n        return size(null, 2);\n    }\n",
                "Path (path)",
                Map.of("experimental", true));

        assertEquals(List.of("framework-may-use"), warnings(result));
        assertTrue(
                helperAfter(result).contains("size(int count) {\n        final @Nullable Path path = null;"),
                helperAfter(result));
    }

    @Test
    void groupedParametersKeepTheirAnnotationsInTheRecord() throws IOException, InputException {
        Refactorings.Result result = onHelper(
                "extract-object-from-arguments",
                "    static int size(@TempDir Path path, @Nullable String name) {\n        return name == null ? 0 : 1;\n"
                        + "    }\n\n    static int all() {\n        return size(null, \"a\");\n    }\n",
                "int (size)",
                Map.of("experimental", true, "parameters", List.of("path", "name"), "typeName", "Place"));

        assertEquals(List.of("framework-may-use"), warnings(result));
        String helper = helperAfter(result);
        assertTrue(helper.contains("record Place(@TempDir Path path, @Nullable String name) {}"), helper);
        assertTrue(helper.contains("        Path path = place.path();"), helper);
        assertTrue(helper.contains("        @Nullable String name = place.name();"), helper);
    }

    @Test
    void annotationsForCheckingToolsAreNoReasonToWarn() throws IOException, InputException {
        Refactorings.Result result = onHelper(
                "extract-method",
                "    static int size(@Nullable String name, int count) {\n"
                        + "        return name == null ? 0 : count * 2;\n    }\n",
                "return (name == null) \\?",
                Map.of("experimental", true, "newName", "isMissing"));

        assertEquals(List.of(), warnings(result));
        assertTrue(helperAfter(result).contains("isMissing(@Nullable String name)"), helperAfter(result));
    }

    private static List<String> warnings(Refactorings.Result result) {
        if (result.outcome() instanceof Outcome.Refused refused) {
            throw new AssertionError(refused.reason().toString());
        }
        return ((Outcome.Success) result.outcome())
                .warnings().stream().map(Warning::code).toList();
    }

    @Test
    void theBuildDoesNotReadTheInputOfTheTool() throws IOException, InputException {
        copy("maven-single");
        InputStream standardInput = System.in;
        InputStream request = new ByteArrayInputStream("next request".getBytes());
        System.setIn(request);
        try {
            rename("src/main/java/shop/Order.java", "int (total)", "sum");
        } finally {
            System.setIn(standardInput);
        }

        assertEquals("next request", new String(request.readAllBytes()));
    }

    @Test
    void renamesInEverySourceSetOfAGradleBuild() throws IOException, InputException {
        assumeTrue(System.getenv("CI") != null || gradleRunsOnThisJava(), "Gradle is not installed for this Java");
        copy("gradle");
        var before = files();

        assertEquals(
                Map.of(
                        "app/src/main/java/app/Cart.java", "        return item.mass() * 2;",
                        "model/src/example/java/example/Use.java", "        return new Item().mass() * 2;",
                        "model/src/main/java/model/Item.java", "    public int mass() {"),
                changedLines(rename("model/src/main/java/model/Item.java", "int (weight)", "mass")));
        assertEquals(before, files());
    }

    @Test
    void stopsWhatABuildLeavesRunning() throws IOException, InputException {
        assumeTrue(File.separatorChar == '/', "The fake build is a shell script");
        copy("maven-single");
        Path number = directory.resolve("process");
        Files.writeString(project.resolve("mvnw"), "(sleep 1000 & echo $! > '" + number + "')\nexit 1\n");

        refusal(rename("src/main/java/shop/Order.java", "int (total)", "sum"));

        long process = Long.parseLong(Files.readString(number).strip());
        assertTrue(ProcessHandle.of(process).filter(ProcessHandle::isAlive).isEmpty());
    }

    @Test
    void aGeneratorCanReadTheCodeThatChanges() throws IOException, InputException {
        assumeTrue(System.getenv("CI") != null || gradleRunsOnThisJava(), "Gradle is not installed for this Java");
        copy("gradle");
        Path script = project.resolve("model/build.gradle");
        Files.writeString(script, Files.readString(script) + """
                def generate = tasks.register('generate') {
                    def input = file('src/main/java/model/Item.java')
                    def output = layout.buildDirectory.dir('names')
                    inputs.file input
                    outputs.dir output
                    doLast {
                        def names = (input.text =~ /public int (\\w+)/).collect { it[1] }.join(' ')
                        def file = new File(output.get().asFile, 'model/Names.java')
                        file.parentFile.mkdirs()
                        file.text = "package model; class Names { String all = \\"${names}\\"; } // ${new Date()}"
                    }
                }
                sourceSets.main.java.srcDir generate
                """);

        assertEquals(
                "generated-code",
                refusal(rename("model/src/main/java/model/Item.java", "int (weight)", "mass"))
                        .code());
        changedLines(rename("model/src/main/java/model/Item.java", "class (Item)", "Item"));
    }

    private static boolean gradleRunsOnThisJava() {
        return System.getenv("RIKTIG_TEST_GRADLE") != null
                && Stream.of(System.getenv("PATH").split(File.pathSeparator))
                        .anyMatch(place -> Files.exists(Path.of(place, "gradle")));
    }

    private void copy(String sample) throws IOException {
        project = directory.resolve("my projects").resolve(sample);
        try (var files = Files.walk(SAMPLES.resolve(sample))) {
            for (Path file : files.toList()) {
                Path copy =
                        project.resolve(SAMPLES.resolve(sample).relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(copy);
                } else {
                    Files.copy(file, copy);
                }
            }
        }
    }

    private Refactorings.Result rename(String file, String pattern, String newName) throws IOException, InputException {
        return Refactorings.run(new Request(
                "rename",
                project.toString(),
                new Request.Location(file, null, null, pattern),
                Map.of("newName", newName, "experimental", true)));
    }

    /** The changed line of each file; the renames here change one line in each. */
    private static Map<String, String> changedLines(Refactorings.Result result) {
        if (result.outcome() instanceof Outcome.Refused refused) {
            throw new AssertionError(refused.reason().toString());
        }
        List<TextEdit> edits = ((Outcome.Success) result.outcome()).edits();
        Map<String, String> sources = result.workspace().sources();
        Map<String, String> lines = new TreeMap<>();
        for (var file : TextEdit.apply(sources, edits).entrySet()) {
            List<String> before = sources.get(file.getKey()).lines().toList();
            List<String> after = file.getValue().lines().toList();
            for (int i = 0; i < after.size(); i++) {
                if (!after.get(i).equals(before.get(i))) {
                    lines.merge(file.getKey(), after.get(i), (a, b) -> a + "\n" + b);
                }
            }
        }
        return lines;
    }

    private static Refusal refusal(Refactorings.Result result) {
        if (result.outcome() instanceof Outcome.Success success) {
            throw new AssertionError("Not refused; warnings: "
                    + success.warnings().stream().map(Warning::message).toList());
        }
        return ((Outcome.Refused) result.outcome()).reason();
    }

    private void write(String file, String text) throws IOException {
        Files.writeString(project.resolve(file), text);
    }

    private void replace(String file, String old, String replacement) throws IOException {
        Path path = project.resolve(file);
        String text = Files.readString(path);
        assertTrue(text.contains(old), old);
        Files.writeString(path, text.replace(old, replacement));
    }

    private TreeSet<String> files() throws IOException {
        TreeSet<String> names = new TreeSet<>();
        try (var files = Files.walk(project)) {
            files.forEach(file -> names.add(file.toString()));
        }
        return names;
    }

    private long builds() throws IOException {
        try (var files = Files.walk(directory.resolve("cache"))) {
            return files.filter(file -> file.endsWith("agent.jar")).count();
        }
    }
}
