# Command line

Each refusal has a code, listed in [refusal-codes.md](../refusal-codes.md).

Install it with npm, which brings its own Java runtime, or download the jar from the releases page, as [Install](../README.md#install) says; until version 1.0, expect prereleases.
The jar needs Java 25: run it with `java -jar riktigrefactor-java-VERSION.jar`, which the examples below call `riktig-java`.
To build it from source instead, run `./mvnw package -DskipTests`, which puts the jar in `target/`.

Every refactoring is experimental, so each command needs `--experimental`; without it the tool refuses with `experimental-refactoring`, before reading the workspace.
`rename` refuses when a string may be used to look the old or new name up by reflection, unless you pass `--allow-dynamic-access`.
What a framework or library expects, such as a field that Jackson maps or a method that JUnit runs, is never a reason to refuse; a changed declaration that has an annotation of a library gets the warning `framework-may-use`.
A refactoring that drops a comment, other than `remove-comment` and `change-comment`, succeeds with the warning `comment-lost`.
`rename` also updates the references in documentation comments that the compiler resolves, such as `{@link #total(int)}`, `@see`, `@throws` and `@param`; one that would no longer be to the same declaration, after any refactoring, gets the warning `link-not-updated`.
One that renames, removes, moves or re-signs what code outside the workspace could be using succeeds with the warning `visible-outside-workspace`.

Preview a rename as a diff:

```shell
riktig-java rename --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17 --new-name total
```

Preview an Extract Non-capturing Lambda / IIFE of the text from line 12, column 19 up to (not including) column 30:

```shell
riktig-java extract-iife --experimental --workspace . --file src/main/java/shop/Order.java --range 12:19-12:30
```

Preview an Extract Method of the same text, as a method named `subtotal`:

```shell
riktig-java extract-method --experimental --workspace . --file src/main/java/shop/Order.java --range 12:19-12:30 --new-name subtotal
```

Preview an Extract Constant of the literal at line 12, columns 19 to 21, as a field named `PRICE`:

```shell
riktig-java extract-constant --experimental --workspace . --file src/main/java/shop/Order.java --range 12:19-12:21 --new-name PRICE
```

Preview a Replace Parameter with Value for the parameter at line 12, column 30:

```shell
riktig-java replace-parameter-with-value --experimental --workspace . --file src/main/java/shop/Order.java --at 12:30
```

Preview a Remove Dead Assignment of the statement at line 12, column 9:

```shell
riktig-java remove-dead-assignment --experimental --workspace . --file src/main/java/shop/Order.java --at 12:9
```

Preview an Extract Variable of the expression at line 12, columns 19 to 30, as a variable named `subtotal`:

```shell
riktig-java extract-variable --experimental --workspace . --file src/main/java/shop/Order.java --range 12:19-12:30 --new-name subtotal
```

Group the parameters `width` and `height` of the method named at line 12, column 16 into a record `Size`, passed as `size`:

```shell
riktig-java extract-object-from-arguments --experimental --workspace . --file src/main/java/shop/Order.java --at 12:16 --parameters width,height --type-name Size --parameter-name size
```

Positions are 1-based, and columns count Unicode scalar values.

- `--apply` writes the changes to disk. It writes nothing, and exits with 2, when a file cannot be written, changed since it was read, or goes through a link to a file outside the workspace.
- `--json` prints the result using the shared protocol, without the diff.
- `--commit-message` prints a suggested commit message in Arlo's Commit Notation; with `--json`, it is the result's `commit`, which is left out otherwise.
  A result that relied on an `allow…` option has the prefix `! r` instead of `. r`, and its body names the option.
  So does one with a warning that something may break, and its body names the codes: `framework-may-use`, `dynamic-access`, `string-matches-name` and `name-in-string`.
  `visible-outside-workspace` alone leaves the prefix `. r`; the body then says that code outside the workspace may be affected.
  A change of comments only has `c` instead of `r`, and `tool-may-read-comment` leaves its prefix `. c`; the body then says that other tools may be affected.
  Its trailers are `Refactor:`, with the refactoring, the location and the request's options as JSON, to replay it, and `Refactor-Tool:`, with the tool's version.
- `--commit` implies `--apply`, then commits with that message; see [committing](#committing).
- `--selection-pattern REGEX` checks the location against the code you mean to change, and can replace `--at` and `--range` (see below).

An option that a command does not take is a usage error.

## Committing

`--commit` stages and commits only the files that the refactoring edited, as the [specification](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/commit-message-generation.md#committing) says.
Other changes stay as they were, staged or not.
It never amends, never pushes, and never skips hooks.

Before it writes anything, it refuses:

- with `not-a-git-repository`, when the workspace is not in a git work tree, or git can't be run;
- with `uncommitted-changes`, when a file that it would edit has staged or unstaged changes, is not tracked (also in a submodule of the workspace's repository), or git is told to overlook its changes (`assume-unchanged`, `skip-worktree`);
- with `uncommitted-changes`, when another file that the check may have relied on is changed, untracked or deleted.
  Without a build file, those are the `.java` files and the files in the workspace that can name declarations, such as `.xml` and `.properties` files.
  With a Maven or Gradle build, it is any file of the repository, because a build may read any, except documents and images outside `src` directories, hidden files other than `.mvn`, and build output.
  Files that git ignores don't count;
- with `uncommitted-changes`, when a merge, cherry-pick or revert is in progress, or files have merge conflicts.

It commits on a detached HEAD, and in a rebase that stopped with nothing left to commit, as git does.
A workspace in a submodule or a linked worktree is committed there.

When git does not make the commit, for example because a hook rejects it or git has no user name, the change stays applied and staged.
The result is a success with the warning `commit-failed`, which holds git's output, and the exit code is 3.
Hooks run as usual, so what a hook itself stages is in the commit too.

## Selection patterns

Line and column numbers are easy to get wrong, so describe the code too.
A `--selection-pattern` must match the whole identifier or keyword at `--at`, or the whole text of `--range`.
With one capturing group, the group is what is acted on, and the rest is the context around it.

Without `--at` and `--range`, the pattern gives the location: it needs one capturing group, and must match exactly once in the file.

```shell
riktig-java rename --experimental --workspace . --file src/main/java/shop/Order.java --selection-pattern 'int (total) =' --new-name sum
```

`replace-duplicate-method` takes `--keep-selection-pattern` for the method to keep.

## Explaining a refusal

```shell
riktig-java explain-refusal evaluation-order
```

It prints what a refusal or warning code means, and what to do next; `--json` prints it as JSON.

## Other commands

Make a method static, with the cursor on its name or a call:

```shell
riktig-java make-method-static --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17
```

Inline a local variable, with the cursor on its name or a use:

```shell
riktig-java inline-variable --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17
```

Move a static member:

```shell
riktig-java move-static-member --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17 --target shop.Pricing
```

Remove an unused import, with the cursor on its line:

```shell
riktig-java remove-unused-import --experimental --workspace . --file src/main/java/shop/Order.java --at 3:1
```

Move a static method to an instance method of its `order` parameter's class:

```shell
riktig-java convert-to-instance-method --experimental --workspace . --file src/main/java/shop/Pricing.java --at 12:17 --receiver order
```

Replace the assignments at the end of each branch of an `if` with returns, with the cursor on the `if`:

```shell
riktig-java return-from-each-branch --experimental --workspace . --file src/main/java/shop/Order.java --at 12:9
```

Turn the `if` at line 12, column 9 into a guard clause:

```shell
riktig-java introduce-guard-clause --experimental --workspace . --file src/main/java/shop/Order.java --at 12:9
```

Unroll a loop, with the cursor on it:

```shell
riktig-java unroll-loop --experimental --workspace . --file src/main/java/shop/Order.java --at 12:9
```

Inline a call of a static method, with the cursor on the call's name:

```shell
riktig-java inline-function --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17
```

Replace a duplicate method (`--at` on the duplicate, which is deleted, and `--keep-at` on the method to keep):

```shell
riktig-java replace-duplicate-method --experimental --workspace . --file src/main/java/shop/Order.java --at 20:17 --keep-at 12:17
```

Replace a comment, or delete it, given exactly [one whole comment](change-comment.md#one-whole-comment); `--new-text -` reads the new one from stdin, as UTF-8:

```shell
riktig-java change-comment --experimental --workspace . --file src/main/java/shop/Order.java --range 12:9-12:21 --new-text "// Ties keep their order."
riktig-java remove-comment --experimental --workspace . --file src/main/java/shop/Order.java --range 12:9-12:21
```

Print a draft issue body, with the version and environment filled in, for you or an AI agent to complete and file (it sends nothing):

```shell
riktig-java report-issue
```

Check whether the tool can refactor in a workspace, before a refactoring is refused for it (it changes nothing; `--json` prints the same report as JSON):

```shell
riktig-java doctor --workspace .
```

`doctor` reports the tool's version, operating system and runtime; whether npm has a newer version (it waits for the registry, and reports an error instead of staying silent); whether the workspace has `.java` files it can load; the refactorings; whether `git` is on the path and the workspace is in a git repository; and, when `CLAUDECODE` is `1`, where Claude Code can find the skill.
It skips the newer-version check when `CI`, `NO_UPDATE_NOTIFIER` or `RIKTIG_NO_UPDATE_CHECK` is set, and for a build from source.
Its exit code is 2 when the workspace does not load, and 0 otherwise; a newer version, an unreachable registry, a missing git repository or a missing skill does not change it.

The exit code of the other commands is 0 on success, 1 when the refactoring is refused, and 2 on an error such as an unknown file.
It is 3 only when `--commit` applied the change but git made no commit.
For the MCP server, `riktig-java mcp`, see [the MCP server](mcp.md).

## Java version

The tool targets Java 25, the newest JDK available where it is developed, and analyzes code as the running JDK's compiler does.
The specification asks for the latest stable language version; moving to it is planned.

## The workspace

A workspace is the directory of a Maven or Gradle build, or a build file in it.
Without a build file, it is a directory whose `.java` files are compiled together against the JDK alone.
But the request is an error that names the directory to open when:

- the directory has no build file, and is where a build around it keeps sources: `src/*/java` (or `kotlin`, `groovy`, `scala`), a directory that `pom.xml` or `build.gradle` names, or such a place in a Gradle subproject;
- the directory is a module or subproject, and others that the project's build compiles use it;
- the directory has no build file, and only directories below it have builds. That counts the directories with `.java` files that are [read](#files).

A build file above the directory's git repository is not looked at, nor is one that has no such tie to the directory.

For a module or subproject, the files of the whole project that the build does not compile can name what changes, as for [those of the workspace](#what-the-build-compiles-apart).
Such a directory is refused when the build does not compile its code, such as a module that only an inactive profile has.
So is a module that a `pom.xml` elsewhere in the git repository, or Gradle settings beside it, list from outside its own parents (`<module>../app</module>`, `includeFlat`).
A workspace that does not compile is refused, because the meaning of its names can't be known.

### Running the build

**Opening a workspace runs its build**, also for a preview and for `doctor`.
A build runs code that the project and its plugins choose, with your permissions: it can use the network and write files.
So use the tool only on code that you would build.

The tool runs the real build because nothing else tells for certain how the code is compiled.
It records what the build passes to the JDK's compiler: source files (generated ones too), class path and module path, Java version, encoding, options and annotation processors.

- It runs the project's own `mvnw` or `gradlew`, or else the `mvn` or `gradle` on the path.
  With both a Maven and a Gradle build, give the build file as the workspace.
- Maven runs `test-compile`, and `package` without tests when that fails.
  Gradle compiles every source set of every project.
- The build of a module or subproject is that of the whole project: the one that lists it as a module, or for Gradle has the settings.
- The build runs in a copy of the project (of its whole git repository, or of the builds around it), so what it writes by relative paths, or below the directories that Maven or Gradle gives it, is not in the project.
  It does use your Maven repository or Gradle home, as any build does.
- The copy has a git repository of its own, with the project's commits, branches, tags, index and basic settings.
  So a build can read the commit or the status, and what it stages, commits, configures or adds as a hook stays in the copy.
  Hooks, credentials and settings of plugins are not copied, and a build can still push to a remote.
  The copy has no git data when git is not on the path, or when it is of a kind that the tool can't copy, such as a linked worktree with reftable references.
- A build can still change the project when something gives it the project's absolute path: a build script, an environment variable such as `MAVEN_OPTS`, your own Maven, Gradle or git settings, or a link to a directory outside the project.
- The tool says on stderr when it starts a build, and where its output goes. The build gets no input.
- A build that takes longer than 20 minutes is stopped, or the number of minutes that the environment variable `RIKTIG_BUILD_MINUTES` gives.
  Processes that a build leaves running are stopped too.
- The build runs on the Java that Maven or Gradle finds: that of `JAVA_HOME`, or else the `java` on the path.
- A build file that names something outside the directory that is copied, such as a parent POM or an included build beside it, is refused.
- When the build fails, such as without the network that it needs, the refusal says what it said.

The copy and its results are kept in the user's cache directory (`~/.cache/riktig-java`, `~/Library/Caches/riktig-java` or `%LOCALAPPDATA%\riktig-java`), or in the directory that `RIKTIG_CACHE_DIR` names.
They are used again until any file but a `.java` file, the list of `.java` files, a `module-info.java`, a library, a plugin or POM that Maven read from its local repository, the environment, or the settings of Maven or Gradle changes.
When it can't use the last one, the tool says on stderr what changed, such as `the environment variable CI is new`.
Which environment variables a build reads can't be seen, because scripts and other programs in it read them too, so all count but the ones named next.
So they are not used after a commit or a new tag when the build seems to read them: through a plugin or build file that names git, or because code that it generates has the commit in it.
Variables of the terminal and the shell's prompt, and those that only identify a session or a call, don't count unless a file of the project names them.
When the build generates code, runs annotation processors, or compiles another language too, a change of any `.java` file makes it run again as well.
A build that looks up a `SNAPSHOT` (also as a parent, BOM or plugin) or a version such as `1.+` runs every time, because the next one could use another library.

### What the build compiles apart

A build compiles code in parts: each module, main code apart from tests.
The tool finds references in every part that can see the code that changes.
It then compiles each part alone, as the build does, before and after the change, and refuses when a name means something else there, or when what it writes needs a newer Java than that part is compiled for.

A `.java` file that the build does not compile, such as one of a module that only a Maven profile has, can't be refactored.
The tool compiles it with the program as far as that goes, and refuses a change (`dynamic-access`) that would give a name or an override in it another meaning.
It also refuses when the file has an old or new name whose meaning it can't tell, because a library is missing or the file has errors, and the file names a class that leads to the one that changes.

Generated files are read, and never edited; a change that would alter what an annotation processor generates is refused.
When the build itself writes Java code that has a name from a file that would change, the tool runs the build once more, with the change, and refuses when that code would be another.
Files that a build makes from the code and that are not Java are not compared, but for those of annotation processors.

Not supported, and refused:

- Lombok, and compiler plugins that change code.
- A change of the members of a class that its module has another version of, as in a multi-release jar.
- Parts that the tool can't also compile together, such as two that depend on each other's code and declare the same class.
- Code for a Java older than 8, or newer than the one that runs the tool.
- `--module-source-path`, and other compilers than the JDK's, such as that of Eclipse.
- A jar of the workspace, used by another module, whose classes were changed or left out when it was packaged.

### Files

These files are not read:

- Files below a directory whose name starts with a dot.
- Files below `node_modules`, and below `build`, `out` or `target`, where builds write.
  Such a directory is read when it is a package that its files declare, is below `src` and not next to a build file (not for `node_modules`), or holds a `pom.xml`, `build.gradle` or `build.gradle.kts`.

A linked directory is not followed: when it leads to `.java` files that the workspace does not hold, the tool stops with an error.
So it does for a `.java` file that is not UTF-8.

Some files that are not Java are read, but never changed: those below `META-INF`, configuration and build files (such as `.properties`, `.xml`, `.yml`, `.json` and `.gradle`), shell scripts, and Kotlin, Groovy, Scala and Clojure sources.
A change that takes away a type or member that one of them names, by the type's full name or in code by its simple name, is refused (`dynamic-access`).
A member alone in such a file, or a name made at run time, is not noticed.

Without a build file, a move that would make main code use test code, or code of one source directory use another that it does not use yet, is refused (`inaccessible`), because a build would compile these apart.

See [limitations](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/limitations.md) for what is out of scope, such as reflection, serialization by name, and updating strings and the plain text of comments.
Unicode escapes (`\uXXXX`) are supported in literals and comments.
A workspace with an escape anywhere else, or with one for a quote, a backslash, `*`, `/` or a line break, is refused.
