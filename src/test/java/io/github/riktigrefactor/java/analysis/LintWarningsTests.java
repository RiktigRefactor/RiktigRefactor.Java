package io.github.riktigrefactor.java.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.converttoinstance.ConvertToInstanceMethod;
import io.github.riktigrefactor.java.extractiife.ExtractIife;
import io.github.riktigrefactor.java.extractmethod.ExtractMethod;
import io.github.riktigrefactor.java.movestatic.MoveStaticMember;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Code that compiles with {@code -Xlint:all -Werror} still does after a refactoring. */
class LintWarningsTests {
    private static final String TYPES = """
            import java.util.*;

            @Deprecated class OldType { String v = "old"; }
            @Deprecated(forRemoval = true) class DoomedType { String v = "doomed"; }
            class Legacy {
                @Deprecated static String old() { return "old"; }
                @Deprecated(forRemoval = true) static String gone() { return "gone"; }
            }
            """;

    private static final String SHOW_OLD = """
            class Shop {
                static void show() {
                    @SuppressWarnings("deprecation") OldType o = new OldType();
                    [System.out.println(o.v);]
                }
            }
            """;

    @TempDir
    Path directory;

    @Test
    void theNewMethodSuppressesWarningsAboutItsParameters() throws IOException {
        assertEquals("""
                class Shop {
                    static void show() {
                        @SuppressWarnings("deprecation") OldType o = new OldType();
                        shown(o);
                    }

                    @SuppressWarnings("deprecation")
                    private static void shown(OldType o) {
                        System.out.println(o.v);
                    }
                }
                """, extractMethod(SHOW_OLD));
    }

    @Test
    void theMethodAroundALambdaSuppressesWarningsAboutItsType() throws IOException {
        assertEquals("""
                class Shop {
                    @SuppressWarnings("deprecation")
                    static void show() {
                        @SuppressWarnings("deprecation") OldType o = new OldType();
                        ((java.util.function.Consumer<OldType>) (oArg) -> { System.out.println(oArg.v); }).accept(o);
                    }
                }
                """, extractIife(SHOW_OLD));
    }

    @Test
    void theLocalAroundALambdaSuppressesWarningsAboutItsType() throws IOException {
        assertEquals("""
                class Shop {
                    static String show() {
                        @SuppressWarnings("rawtypes") Map m = new HashMap<String, String>();
                        @SuppressWarnings("rawtypes")
                        String text = ((java.util.function.Function<java.util.Map, java.lang.String>) (mArg) -> mArg.toString()).apply(m);
                        return text;
                    }
                }
                """, extractIife("""
                class Shop {
                    static String show() {
                        @SuppressWarnings("rawtypes") Map m = new HashMap<String, String>();
                        String text = [m.toString()];
                        return text;
                    }
                }
                """));
    }

    @ParameterizedTest
    @ValueSource(strings = {"""
                class Shop {
                    static void show() { @SuppressWarnings("removal") DoomedType o = new DoomedType(); [System.out.println(o.v);] }
                }
                """, """
                class Shop {
                    static void show() { @SuppressWarnings("rawtypes") Map m = new HashMap<String, String>(); [System.out.println(m.size());] }
                }
                """, """
                class Shop {
                    @SuppressWarnings("unused")
                    static int show() { @SuppressWarnings({"rawtypes", "deprecation"}) Map<OldType, Map> m = new HashMap<OldType, Map>(); return [m.size() + 1]; }
                }
                """, """
                class Shop {
                    @SuppressWarnings(value = {})
                    static int show() { @SuppressWarnings("rawtypes") Map m = new HashMap<String, String>(); return [m.size() + 1]; }
                }
                """, """
                class Shop {
                    static final String NAME = "deprecation";
                    @SuppressWarnings(NAME)
                    static int show() { OldType o = new OldType(); @SuppressWarnings("rawtypes") Map m = new HashMap<String, String>(); return [o.v.length() + m.size()]; }
                }
                """, """
                class Shop {
                    static void show() {
                        @SuppressWarnings("rawtypes") Map a = new HashMap<String, String>();
                        @SuppressWarnings("rawtypes") List b = new ArrayList<String>();
                        [a = new TreeMap<String, String>(); b = new LinkedList<String>();]
                        System.out.println(a.size() + b.size());
                    }
                }
                """})
    void nothingNewIsWarnedAboutAfterAnExtraction(String shop) throws IOException {
        extractMethod(shop);
        extractIife(shop);
    }

    @Test
    void codeThatIsWarnedAboutAlreadyGetsNoAnnotation() {
        String source = TYPES + """
                class Shop {
                    static void show() {
                        OldType o = new OldType();
                        [System.out.println(o.v);]
                    }
                }
                """;

        assertEquals(false, extracted(source, "method").contains("@SuppressWarnings"));
        assertEquals(false, extracted(source, "iife").contains("@SuppressWarnings"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "static String moved() { return Legacy.old(); }",
                "static String moved() { return Legacy.gone(); }",
                "static String moved() { List l = new ArrayList(); l.add(\"r\"); return l.toString(); }",
                "@SuppressWarnings(\"unchecked\") static String moved() { List l = new ArrayList(); l.add(\"r\"); return l.toString(); }",
                "/** A list. */\n    static List moved = null;",
                "static void moved() { OldType o = null; List<OldType> l = null; }"
            })
    void aMovedMemberKeepsWhatItsClassSuppressed(String member) throws IOException {
        for (String annotation :
                List.of("@SuppressWarnings({\"deprecation\", \"removal\", \"rawtypes\", \"unchecked\"})")) {
            assertCompiles(move(annotation, member));
        }
    }

    @Test
    void aMovedMemberSuppressesOnlyWhatItNeeds() throws IOException {
        String after = move(
                "@SuppressWarnings({\"deprecation\", \"rawtypes\"})", "static String moved() { return Legacy.old(); }");

        assertEquals("""
                class Target {
                    @SuppressWarnings("deprecation")
                    static String moved() { return Legacy.old(); }
                }
                """, after.substring(after.indexOf("class Target")));
    }

    @Test
    void aMemberOfADeprecatedClassMayUseDeprecatedCodeWhereverItMoves() throws IOException {
        assertCompiles(move("@Deprecated", "static String moved() { return Legacy.old(); }"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "static String moved(Target t) { return Legacy.old(); }",
                "static String moved(Target t) { return Legacy.gone(); }",
                "static String moved(Target t) { List l = new ArrayList(); l.add(\"r\"); return l.toString(); }",
                "@SuppressWarnings(\"unchecked\") static String moved(Target t) { List l = new ArrayList(); l.add(\"r\"); return l.toString(); }",
                "/** A list. */\n    static List moved(Target t) { return null; }"
            })
    void aConvertedMethodKeepsWhatItsClassSuppressed(String method) throws IOException {
        convert("@SuppressWarnings({\"deprecation\", \"removal\", \"rawtypes\", \"unchecked\"})", method);
    }

    @Test
    void aConvertedMethodSuppressesOnlyWhatItNeeds() throws IOException {
        String after = convert(
                "@SuppressWarnings({\"deprecation\", \"rawtypes\"})",
                "static String moved(Target t) { return Legacy.old(); }");

        assertEquals("""
                class Target {
                    @SuppressWarnings("deprecation")
                    String moved() { return Legacy.old(); }
                }
                """, after.substring(after.indexOf("class Target")));
    }

    @Test
    void aMethodOfADeprecatedClassMayUseDeprecatedCodeWhenConverted() throws IOException {
        convert("@Deprecated", "static String moved(Target t) { return Legacy.old(); }");
    }

    @Test
    void aMethodOfANestedClassKeepsWhatTheOuterClassSuppressed() throws IOException {
        convert(TYPES + """
                @SuppressWarnings("deprecation")
                class Outer {
                    static class Source {
                        static String moved(Target t) { return Legacy.old(); }
                    }
                }

                class Target {
                }
                """);
    }

    @Test
    void aConvertedMethodWithACallElsewhereKeepsWhatItsClassSuppressed() throws IOException {
        String after = convert(TYPES + """
                class Shop {
                    static String show() { return Source.moved(new Target()); }
                }

                @SuppressWarnings("deprecation")
                class Source {
                    static String moved(Target t) { return Legacy.old(); }
                }

                class Target {
                }
                """);

        assertEquals("""
                class Target {
                    @SuppressWarnings("deprecation")
                    String moved() { return Legacy.old(); }
                }
                """, after.substring(after.indexOf("class Target")));
    }

    @Test
    void aConvertedMethodNeedsNothingThatItsNewClassSuppresses() throws IOException {
        String after = convert(TYPES + """
                @SuppressWarnings("deprecation")
                class Source {
                    static String moved(Target t) { return Legacy.old(); }
                }

                @SuppressWarnings("deprecation")
                class Target {
                }
                """);

        assertEquals("""
                class Target {
                    String moved() { return Legacy.old(); }
                }
                """, after.substring(after.indexOf("class Target")));
    }

    private String convert(String annotation, String method) throws IOException {
        return convert(TYPES + annotation + "\nclass Source {\n    " + method + "\n}\n\nclass Target {\n}\n");
    }

    private String convert(String source) throws IOException {
        assertCompiles(source);
        int cursor = source.lastIndexOf("moved");
        String after =
                result(source, ConvertToInstanceMethod.run(Map.of("Shop.java", source), "Shop.java", cursor, "t"));
        assertCompiles(after);
        return after;
    }

    private String move(String annotation, String member) throws IOException {
        String source = TYPES + annotation + "\nclass Source {\n    " + member + "\n}\n\nclass Target {\n}\n";
        assertCompiles(source);
        String after = result(
                source,
                MoveStaticMember.run(Map.of("Shop.java", source), "Shop.java", source.lastIndexOf("moved"), "Target"));
        assertCompiles(after);
        return after;
    }

    private String extractMethod(String shop) throws IOException {
        return extractAndCompile(shop, "method");
    }

    private String extractIife(String shop) throws IOException {
        return extractAndCompile(shop, "iife");
    }

    private String extractAndCompile(String shop, String kind) throws IOException {
        assertCompiles(TYPES + shop.replace("[", "").replace("]", ""));
        String after = extracted(TYPES + shop, kind);
        assertCompiles(after);
        return after.substring(TYPES.length());
    }

    private static String extracted(String marked, String kind) {
        int start = marked.indexOf('[');
        int end = marked.indexOf(']') - 1;
        String source = marked.replace("[", "").replace("]", "");
        Map<String, String> sources = Map.of("Shop.java", source);
        return result(
                source,
                kind.equals("method")
                        ? ExtractMethod.run(sources, "Shop.java", start, end, "shown")
                        : ExtractIife.run(sources, "Shop.java", start, end));
    }

    private static String result(String source, Outcome outcome) {
        List<TextEdit> edits = assertInstanceOf(Outcome.Success.class, outcome, outcome.toString())
                .edits();
        return TextEdit.apply(Map.of("Shop.java", source), edits).get("Shop.java");
    }

    private void assertCompiles(String source) throws IOException {
        Path classes = Files.createTempDirectory(directory, "classes");
        assertEquals(
                List.of(),
                Program.of(Map.of("Shop.java", source))
                        .compile(List.of("-Xlint:all", "-Werror", "-proc:none", "-d", classes.toString())),
                source);
    }
}
