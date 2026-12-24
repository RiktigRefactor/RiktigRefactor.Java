package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.riktigrefactor.java.rename.Rename;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Java files that no part of a build compiles have to go on working too, as far as the tool can tell. */
class UncompiledCodeTests {
    private static final String ACCEPTED = "accepted";

    private final Map<String, String> program = new TreeMap<>(Map.of(
            "core/Report.java",
            """
            package core;

            public class Report {
                public String render() {
                    return body() + footer();
                }

                protected String body() {
                    return "plain";
                }

                protected String footer() {
                    return "";
                }

                public void print(int number) {}

                public void show(char letter) {}
            }
            """,
            "core/Reports.java",
            """
            package core;

            import java.util.List;

            public class Reports {
                public static Report standard() {
                    return new Report();
                }

                public static List<Report> all() {
                    return List.of();
                }
            }
            """,
            "core/Titled.java",
            """
            package core;

            public interface Titled {
                default String title() {
                    return "none";
                }
            }
            """,
            "core/Heading.java",
            """
            package core;

            public class Heading {
                public String text() {
                    return "text";
                }
            }
            """,
            "core/pieces.java",
            """
            package core;

            class Piece {}
            """));

    private final Map<String, String> uncompiled = new TreeMap<>();

    /** The file that is in the way of a rename, or "accepted". */
    private String rename(String declaration, String newName) {
        String file = null;
        for (var source : program.entrySet()) {
            if (source.getValue().contains(declaration)) {
                file = source.getKey();
            }
        }
        int end = declaration.indexOf('(');
        String signature = end < 0 ? declaration : declaration.substring(0, end);
        int cursor = program.get(file).indexOf(declaration) + signature.lastIndexOf(' ') + 1;
        Outcome renamed = Rename.run(program, file, cursor, newName);
        assertTrue(renamed instanceof Outcome.Success, renamed.toString());
        Outcome checked = OtherFiles.check(
                new Workspace(Path.of("."), program, new ArrayList<>(uncompiled.keySet()), uncompiled),
                program,
                uncompiled,
                renamed,
                Refactoring.RENAME,
                false);
        if (checked instanceof Outcome.Refused refused) {
            assertTrue(
                    List.of("dynamic-access", "separate-compilations")
                            .contains(refused.reason().code()),
                    refused.reason().toString());
            return refused.reason().file();
        }
        return ACCEPTED;
    }

    @Test
    void anOverrideInAClassThatInheritsThroughAnother() {
        uncompiled.put("extras/Base.java", "package extras; abstract class Base extends core.Report {}");
        uncompiled.put(
                "extras/Html.java",
                "package extras; class Html extends Base { protected String body() { return \"\"; } }");

        assertEquals("extras/Html.java", rename("String body()", "content"));
        assertEquals(ACCEPTED, rename("String footer()", "tail"));
    }

    @Test
    void aSubclassThatDeclaresTheNewName() {
        uncompiled.put(
                "extras/Html.java",
                "package extras; class Html extends core.Report { protected String heading() { return \"\"; } }");

        assertEquals("extras/Html.java", rename("String footer()", "heading"));
    }

    @Test
    void aCallOnAnObjectWhoseClassTheFileDoesNotName() {
        uncompiled.put("Use.java", "class Use { void use() { var r = core.Reports.standard(); r.render(); } }");

        assertEquals("Use.java", rename("String render()", "text"));
        assertEquals(ACCEPTED, rename("String footer()", "tail"));
    }

    @Test
    void aCallInALambda() {
        uncompiled.put(
                "Use.java",
                "class Use { void use() { core.Reports.all().forEach(r -> System.out.println(r.render())); } }");

        assertEquals("Use.java", rename("String render()", "text"));
    }

    @Test
    void aCallThatWouldFindTheNewOverload() {
        uncompiled.put("Use.java", "class Use { void use() { core.Reports.standard().print('c'); } }");

        assertEquals("Use.java", rename("void show(", "print"));
    }

    @Test
    void anInheritedMethodThatWouldImplementAnother() {
        uncompiled.put("Both.java", "class Both extends core.Report implements core.Titled {}");

        assertEquals("Both.java", rename("String render()", "title"));
    }

    @Test
    void aStringForReflection() {
        uncompiled.put(
                "Use.java",
                "class Use { Object use() throws Exception { return Class.forName(\"x\").getMethod(\"render\"); } }");

        assertEquals("Use.java", rename("String render()", "text"));
    }

    @Test
    void aTypeThatIsNamed() {
        uncompiled.put("Use.java", "package core; class Use { Piece piece; }");

        assertEquals("Use.java", rename("class Piece", "Title"));
    }

    @Test
    void aClassInTheSamePackageThatHasTheNewName() {
        uncompiled.put("more/core/Title.java", "package core; class Title {}");

        assertEquals("more/core/Title.java", rename("class Piece", "Title"));
    }

    @Test
    void namesOfOtherThings() {
        uncompiled.put("Use.java", """
                import core.Reports;

                class Use {
                    static class Page {
                        String render() { return ""; }
                    }

                    // Report.render
                    String use() { return Reports.standard().hashCode() + new Page().render(); }
                }
                """);

        assertEquals(ACCEPTED, rename("String render()", "text"));
    }

    @Test
    void namesOfALibraryThatIsNotThere() {
        uncompiled.put("Use.java", """
                import static org.assertion.Assertions.footer;
                import core.Reports;
                import org.pages.Page;
                import org.pages.Settings;

                @Settings(render = "x")
                class Use extends Page {
                    Page page;

                    Object use() {
                        footer(Reports.standard());
                        return page.render() + Page.render();
                    }
                }
                """);

        assertEquals(ACCEPTED, rename("String render()", "text"));
        assertEquals(ACCEPTED, rename("String footer()", "tail"));
    }

    @Test
    void aNameThatCouldBeAnything() {
        uncompiled.put("Use.java", "class Use { Object use() { return Factory.with(core.Reports.all()).render(); } }");
        uncompiled.put("Other.java", "class Other { Object use() { return Factory.make().render(); } }");

        assertEquals("Use.java", rename("String render()", "text"));

        uncompiled.remove("Use.java");
        assertEquals(ACCEPTED, rename("String render()", "text"));
    }

    @Test
    void aFileWithSyntaxErrors() {
        uncompiled.put("Template.java", "package ${package}; class Use { void render(core.Reports all) {} }");

        assertEquals("Template.java", rename("String render()", "text"));
        assertEquals(ACCEPTED, rename("String footer()", "tail"));

        uncompiled.put("Template.java", "package ${package}; class Use { void render() {} }");
        assertEquals(ACCEPTED, rename("String render()", "text"));
    }

    @Test
    void aClassThatThereAreTwoOf() {
        uncompiled.put("a/x/Base.java", "package x; class Base extends core.Report {}");
        uncompiled.put("b/x/Base.java", "package x; class Base {}");
        uncompiled.put(
                "c/x/Html.java", "package x; class Html extends Base { protected String body() { return \"\"; } }");

        assertEquals("c/x/Html.java", rename("String body()", "content"));
    }

    @Test
    void severalProgramsWithTheSameClasses() {
        for (String directory : List.of("a", "b", "c")) {
            uncompiled.put(directory + "/Main.java", "class Main { Page page; String s = page.render(); }");
            uncompiled.put(directory + "/Page.java", "class Page extends Object { String render() { return \"\"; } }");
        }

        assertEquals(ACCEPTED, rename("String render()", "text"));

        uncompiled.put("c/Page.java", "class Page extends core.Report {}");
        assertEquals("c/Main.java", rename("String render()", "text"));
    }

    @Test
    void aVersionOfAClassOfTheProgram() {
        uncompiled.put(
                "java9/core/Report.java",
                "package core; public class Report { public String render() { return \"\"; } }");

        assertEquals("java9/core/Report.java", rename("String render()", "text"));
        assertEquals(ACCEPTED, rename("String text()", "words"));
    }

    @Test
    void anotherVersionOfAClassThatInheritsWhatIsRenamed() {
        program.put("core/Fancy.java", "package core; class Fancy extends Report {}");
        uncompiled.put(
                "java9/core/Fancy.java", "package core; class Fancy { public String render() { return \"\"; } }");

        assertEquals("java9/core/Fancy.java", rename("String render()", "text"));
        assertEquals(ACCEPTED, rename("String text()", "words"));
    }
}
