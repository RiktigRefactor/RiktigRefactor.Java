package io.github.riktigrefactor.java;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Files that are not Java can name a declaration, which then must keep its name. */
class OtherFilesTests {
    private static final String BOOT = """
            package app;

            class Boot {
                static void start() {}

                static void other() {}

                static class Fast implements Runnable {
                    public void run() {}
                }
            }
            """;

    @TempDir
    Path directory;

    @BeforeEach
    void writeTheProgram() throws IOException {
        write("src/main/java/app/Boot.java", BOOT);
    }

    private void write(String file, String text) throws IOException {
        Path path = directory.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }

    private Refactorings.Result rename(String pattern, boolean allowDynamicAccess) throws IOException, InputException {
        return Refactorings.run(new Request(
                "rename",
                directory.toString(),
                new Request.Location("src/main/java/app/Boot.java", null, null, pattern),
                Map.of("newName", "changed", "experimental", true, "allowDynamicAccess", allowDynamicAccess)));
    }

    /** The place of the refusal, or "accepted". */
    private String refusalOf(String pattern) throws IOException, InputException {
        Refactorings.Result result = rename(pattern, false);
        if (result.outcome() instanceof Outcome.Success) {
            return "accepted";
        }
        Refusal refusal = ((Outcome.Refused) result.outcome()).reason();
        assertEquals("dynamic-access", refusal.code());
        return refusal.file() + ":" + refusal.start();
    }

    @Test
    void aProviderInMetaInf() throws IOException, InputException {
        write("src/main/resources/META-INF/services/java.lang.Runnable", "app.Boot$Fast\n");

        assertEquals("src/main/resources/META-INF/services/java.lang.Runnable:0", refusalOf("class (Fast)"));
        assertEquals("accepted", refusalOf("void (other)"));
    }

    @Test
    void aServiceInMetaInf() throws IOException, InputException {
        write("src/main/resources/META-INF/services/app.Boot$Fast", "# none yet\n");

        assertEquals("src/main/resources/META-INF/services/app.Boot$Fast:0", refusalOf("class (Fast)"));
    }

    @Test
    void aPropertyWhoseValueOrKeyNamesAClassOrAMember() throws IOException, InputException {
        write("src/main/resources/logging.properties", "handlers=app.Boot$Fast\napp.Boot.start=1\n");

        assertEquals("src/main/resources/logging.properties:9", refusalOf("class (Fast)"));
        assertEquals("src/main/resources/logging.properties:32", refusalOf("void (start)"));
        assertEquals("accepted", refusalOf("void (other)"));
    }

    @Test
    void theClassAroundTheNamedOne() throws IOException, InputException {
        write("app.properties", "start=app.Boot$Fast\n");

        assertEquals("app.properties:6", refusalOf("class (Boot)"));
    }

    @Test
    void aMemberNamedWithItsClass() throws IOException, InputException {
        write("beans.xml", "<bean class=\"app.Boot\" init-method=\"start\"><other/></bean>\n");

        assertEquals("beans.xml:36", refusalOf("void (start)"));
        assertEquals("accepted", refusalOf("void (other)"));
    }

    @Test
    void aSourceOfAnotherLanguage() throws IOException, InputException {
        write("src/main/kotlin/app/Use.kt", "package app\nfun use() = Boot.start()\n");

        assertEquals("src/main/kotlin/app/Use.kt:29", refusalOf("void (start)"));
        assertEquals("accepted", refusalOf("void (other)"));
    }

    @Test
    void namesThatOnlyLookAlike() throws IOException, InputException {
        write("app.properties", "a=app.Bootstrap\nb=my.app.Boot\nstart=1\n");
        write("build/app.properties", "a=app.Boot\n");
        write("notes.txt", "app.Boot\n");

        assertEquals("accepted", refusalOf("class (Boot)"));
        assertEquals("accepted", refusalOf("void (start)"));
    }

    @Test
    void anAllowedMentionGivesAWarning() throws IOException, InputException {
        write("app.properties", "start=app.Boot\n");

        Outcome outcome = rename("class (Boot)", true).outcome();

        assertEquals(
                List.of("dynamic-access app.properties"),
                ((Outcome.Success) outcome)
                        .warnings().stream()
                                .map(warning -> warning.code() + " " + warning.file())
                                .toList());
    }

    @Test
    void aMemberThatMoves() throws IOException, InputException {
        write("beans.xml", "<bean class=\"app.Boot\" init-method=\"start\"/>\n");
        write("src/main/java/app/Other.java", "package app;\n\nclass Other {}\n");

        Outcome outcome = Refactorings.run(new Request(
                        "move-static-member",
                        directory.toString(),
                        new Request.Location("src/main/java/app/Boot.java", null, null, "void (start)"),
                        Map.of("target", "app.Other", "experimental", true)))
                .outcome();

        assertEquals("beans.xml", ((Outcome.Refused) outcome).reason().file());
    }
}
