package io.github.riktigrefactor.java.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What a build finds in its copy of the project, and what it can't change from there. */
class ProjectFilesTests {
    @TempDir
    Path temporary;

    private Path directory;
    private Path project;
    private Path copy;

    @BeforeEach
    void makeAProject() throws IOException {
        directory = temporary.toRealPath();
        project = directory.resolve("my project");
        copy = directory.resolve("the copy");
        write("src/Main.java", "class Main {}\n");
        write(".idea/misc.xml", "<project />\n");
        write(".gitignore", "*.log\n");
    }

    @Test
    void theCopyHasItsOwnRepository() throws IOException {
        Git.initialize(project);
        Git.run(project, "gc", "--quiet");

        assertReadsTheSameAndChangesNothing(project);
    }

    @Test
    void changesOfTheProjectAreChangesInTheCopy() throws IOException {
        Git.initialize(project);
        write("src/Main.java", "class Main { int changed; }\n");
        write("src/Staged.java", "class Staged {}\n");
        Git.run(project, "add", "src/Staged.java");
        write("src/Untracked.java", "class Untracked {}\n");
        Files.delete(project.resolve(".gitignore"));

        assertEquals(4, Git.run(project, "status", "--porcelain").lines().count());
        assertReadsTheSameAndChangesNothing(project);
    }

    @Test
    void aLinkedWorktree() throws IOException {
        Git.initialize(project);
        Path worktree = directory.resolve("worktree");
        Git.run(project, "worktree", "add", "--quiet", "-b", "other", worktree.toString());
        Files.writeString(worktree.resolve("src/More.java"), "class More {}\n");
        Git.run(worktree, "add", "--all");
        Git.run(worktree, "commit", "--quiet", "--message=Second");

        assertReadsTheSameAndChangesNothing(worktree);
    }

    @Test
    void aSubmoduleAndTheProjectAroundIt() throws IOException {
        Path library = directory.resolve("library");
        Files.createDirectories(library);
        Files.writeString(library.resolve("Library.java"), "class Library {}\n");
        Git.initialize(library);
        Git.initialize(project);
        Git.run(
                project,
                "-c",
                "protocol.file.allow=always",
                "submodule",
                "--quiet",
                "add",
                library.toUri().toString(),
                "lib");
        Git.run(project, "commit", "--quiet", "--message=Second");
        Git.nameTheAuthor(project.resolve("lib"));

        assertReadsTheSameAndChangesNothing(project);

        ProjectFiles.deleteRecursively(copy);
        assertReadsTheSameAndChangesNothing(project.resolve("lib"));
    }

    @Test
    void aCloneThatIsShallowAndOneThatBorrowsObjects() throws IOException {
        Git.initialize(project);
        write("src/More.java", "class More {}\n");
        Git.run(project, "add", "--all");
        Git.run(project, "commit", "--quiet", "--message=Second");
        Git.run(directory, "clone", "--quiet", "--depth=1", project.toUri().toString(), "shallow");
        Git.run(directory, "clone", "--quiet", "--shared", project.toString(), "shared");
        Files.writeString(
                directory.resolve("shared/.git/objects/info/alternates"), "../../../my project/.git/objects\n");

        for (String clone : new String[] {"shallow", "shared"}) {
            Git.nameTheAuthor(directory.resolve(clone));
            Git.run(directory.resolve(clone), "tag", "--force", "v1");
            assertReadsTheSameAndChangesNothing(directory.resolve(clone));
            ProjectFiles.deleteRecursively(copy);
        }
    }

    @Test
    void aRepositoryThatNamesObjectsBySha256() throws IOException {
        Git.initialize(project, "--object-format=sha256");

        assertReadsTheSameAndChangesNothing(project);
    }

    @Test
    void aRepositoryThatKeepsItsReferencesInTables() throws IOException {
        try {
            Git.initialize(project, "--ref-format=reftable");
        } catch (AssertionError error) {
            assumeTrue(!error.getMessage().contains("unknown option"), "This git has no reftable");
            throw error;
        }

        assertReadsTheSameAndChangesNothing(project);

        // Its references are in two sets of tables.
        Path worktree = directory.resolve("worktree");
        Git.run(project, "worktree", "add", "--quiet", "-b", "other", worktree.toString());
        ProjectFiles.deleteRecursively(copy);
        ProjectFiles.in(worktree).copyTo(copy);
        assertFalse(Files.exists(copy.resolve(".git")));
    }

    @Test
    void leavesOutSettingsThatHoldSecretsOrLeadElsewhere() throws IOException {
        Git.initialize(project);
        Git.run(project, "config", "core.hooksPath", project.resolve("hooks").toString());
        Git.run(project, "config", "core.worktree", project.toString());
        Git.run(project, "config", "http.https://example.com/.extraheader", "AUTHORIZATION: basic secret");
        Git.run(project, "config", "credential.helper", "store --file=secret");
        Git.run(project, "remote", "add", "origin", "https://someone:secret@example.com/a.git");
        Git.run(project, "remote", "add", "other", "ssh://git:secret@example.com/a.git");
        Git.run(project, "remote", "add", "short", "git@example.com:a.git");

        assertReadsTheSameAndChangesNothing(project);

        String config = Files.readString(copy.resolve(".git/config"));
        assertFalse(config.contains("secret"), config);
        assertFalse(config.contains("my project"), config);
        assertEquals("https://example.com/a.git\n", Git.run(copy, "config", "remote.origin.url"));
        assertEquals("ssh://git@example.com/a.git\n", Git.run(copy, "config", "remote.other.url"));
        assertEquals("git@example.com:a.git\n", Git.run(copy, "config", "remote.short.url"));
    }

    @Test
    void goesWithoutGitDataThatItCantRead() throws IOException {
        Git.initialize(project);
        Git.run(project, "config", "core.repositoryFormatVersion", "1");
        Git.run(project, "config", "extensions.somethingNew", "true");

        ProjectFiles.in(project).copyTo(copy);

        assertFalse(Files.exists(copy.resolve(".git")));
        assertTrue(Files.exists(copy.resolve("src/Main.java")));
    }

    @Test
    void linksIntoTheProjectLeadIntoTheCopy() throws IOException {
        link("absolute", project.resolve("src"));
        link("relative", Path.of("src"));
        link("viaOutside", Path.of("..", "my project", "src"));
        link("around", Path.of(".."));

        ProjectFiles.in(project).copyTo(copy);

        for (String name : new String[] {"absolute", "relative", "viaOutside"}) {
            assertEquals(copy.resolve("src"), copy.resolve(name).toRealPath(), name);
        }
        assertFalse(Files.exists(copy.resolve("around")));
    }

    @Test
    void variablesDoNotLeadTheBuildToTheProject() {
        Map<String, String> environment = new HashMap<>(Map.of(
                "GIT_DIR", "/project/.git",
                "GIT_INDEX_FILE", "/project/.git/index",
                "GIT_WORK_TREE", "/project",
                "MAVEN_BASEDIR", "/project",
                "PWD", "/project",
                "GIT_AUTHOR_NAME", "Tester"));

        ProjectBuild.keepInTheCopy(environment, copy, directory);

        assertEquals(
                Map.of(
                        "GIT_AUTHOR_NAME", "Tester",
                        "GIT_CEILING_DIRECTORIES", directory.toString(),
                        "PWD", copy.toString()),
                environment);
    }

    private void link(String name, Path target) throws IOException {
        try {
            Files.createSymbolicLink(project.resolve(name), target);
        } catch (FileSystemException notAllowed) {
            assumeTrue(false, "Windows lets only some users make links");
        }
    }

    private void assertReadsTheSameAndChangesNothing(Path original) throws IOException {
        var before = Git.contents(directory);

        ProjectFiles.in(original).copyTo(copy);

        for (String question : new String[] {
            "status --porcelain", "log --format=%H%d", "describe --tags --always", "for-each-ref", "symbolic-ref HEAD"
        }) {
            assertEquals(Git.run(original, question.split(" ")), Git.run(copy, question.split(" ")), question);
        }
        Files.writeString(copy.resolve("New.java"), "class New {}\n");
        Files.writeString(copy.resolve(".git/hooks/post-commit"), "#!/bin/sh\n");
        Git.run(copy, "add", "-A");
        Git.run(copy, "commit", "--quiet", "--message=From the build");
        Git.run(copy, "tag", "built");
        Git.run(copy, "config", "core.hooksPath", "changed");
        Git.run(copy, "gc", "--quiet", "--prune=now");

        var after = Git.contents(directory);
        after.keySet().removeIf(name -> Path.of(name).startsWith(copy.getFileName()));
        assertEquals(before, after);
    }

    private void write(String file, String text) throws IOException {
        Files.createDirectories(project.resolve(file).getParent());
        Files.writeString(project.resolve(file), text);
    }
}
