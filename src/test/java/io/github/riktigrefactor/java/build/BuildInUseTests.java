package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildInUseTests {
    @TempDir
    Path entry;

    @Test
    void aBuildIsDeletedOnlyWhenNothingReadsIt() throws IOException {
        Path build = Files.createDirectories(entry.resolve("build"));
        Files.writeString(build.resolve("Some.class"), "");

        try (BuildInUse first = BuildInUse.of(build)) {
            BuildInUse.of(build).close();
            BuildInUse.deleteUnlessInUse(build);
            assertTrue(Files.exists(build.resolve("Some.class")), first.toString());
        }

        BuildInUse.deleteUnlessInUse(build);
        assertFalse(Files.exists(build));
    }
}
