package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildKeyTests {
    @TempDir
    Path project;

    private final Map<String, String> environment = new HashMap<>(Map.of("JAVA_HOME", "/jdk"));

    private BuildKey key() throws IOException {
        return BuildKey.of(ProjectFiles.in(project), environment, new byte[0]);
    }

    private String changeAfter(Map<String, String> added) throws IOException {
        BuildKey before = key();
        environment.putAll(added);
        BuildKey after = key();
        assertEquals(before.whole().equals(after.whole()), after.whatChangedSince(before.traces()) == null);
        return after.whatChangedSince(before.traces());
    }

    @Test
    void namesAVariableThatIsNew() throws IOException {
        assertEquals("the environment variable CI is new", changeAfter(Map.of("CI", "true")));
    }

    @Test
    void namesAVariableThatChanged() throws IOException {
        assertEquals("the environment variable JAVA_HOME changed", changeAfter(Map.of("JAVA_HOME", "/other")));
    }

    @Test
    void namesAVariableThatIsGone() throws IOException {
        BuildKey before = key();
        environment.remove("JAVA_HOME");
        assertEquals("the environment variable JAVA_HOME is gone", key().whatChangedSince(before.traces()));
    }

    @Test
    void namesAChangeOfTheProject() throws IOException {
        BuildKey before = key();
        Files.writeString(project.resolve("pom.xml"), "<project/>");
        assertEquals(
                "a file of the project that is not Java, or the list of its files changed",
                key().whatChangedSince(before.traces()));
    }

    @Test
    void variablesOfTheTerminalAndTheSessionDoNotMatter() throws IOException {
        assertEquals(
                null,
                changeAfter(Map.of(
                        "TERM", "xterm", "LS_COLORS", "di=34", "PROMPT_COMMAND", "date", "XDG_SESSION_ID", "7")));
    }

    @Test
    void aVariableOfTheTerminalMattersWhenTheProjectNamesIt() throws IOException {
        Files.writeString(project.resolve("build.gradle"), "version = System.getenv('KITTY_THEME')");
        assertEquals("the environment variable KITTY_THEME is new", changeAfter(Map.of("KITTY_THEME", "dark")));
    }

    @Test
    void doesNotKeepTheValueOfAVariable() throws IOException {
        environment.put("TOKEN", "a secret");
        assertNotEquals(null, key().traces().get("the environment variable TOKEN"));
        assertFalse(key().traces().toString().contains("a secret"));
    }
}
