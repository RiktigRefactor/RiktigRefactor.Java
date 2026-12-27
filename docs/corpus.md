# The attack corpus

The corpus keeps the programs that [adversarial passes](hazards.md#adversarial-passes) wrote to break the refactorings, including the ones that failed to.
What a refactoring handles today can break when a rule is relaxed or a check is rewritten, so the attacks are repeated instead of being invented again.

## Running it

```shell
mise run corpus
```

It takes about ten minutes on two cores, so `./build-and-test` skips it; CI runs it every night.
It needs `mvn` and `gradle` on the `PATH`, for the programs that have a build.
Run it before you push a change to what a refactoring accepts or how it edits.
To run some programs, give a part of their path: `RIKTIG_CORPUS=core/ext mise run corpus`.

Each program is compiled and run before and after each attack on it:

- An accepted attack whose program no longer compiles, or prints something else or ends in another way, fails the test.
  Fix the refactoring; there is no way to approve it, unless it is a documented limitation.
- Otherwise the verdicts are compared with `src/test/corpus/verdicts.approved.txt`: `accepted`, or `refused` with its code.
  A difference is not always a bug, but it must be reviewed.
  When a refusal becomes accepted, check that there is an argument for why it is safe; when it is right, replace the approved file with `verdicts.received.txt`.

`target/corpus-failures.md` has the program, the change and both outputs of each failure; the workflow shows it in its summary.

## Format

The programs are in `src/test/corpus/<pass>/`, one file per program:

```java
// ATTACK a rename --new-name total
// ATTACK b extract-method --new-name twice
// LIMITATION a the program puts the name together at run time.
// MAIN app.Main
// JAVAC -Xlint:all -Werror
//// FILE app/Main.java
package app;
public class Main {
    static int /*@a*/count = 2;
    public static void main(String[] args) { System.out.println(/*[b*/2 * count/*]b*/); }
}
//// FILE app/names.properties
name=value
```

- `// ATTACK <id> <refactoring> [options]` is one use of a refactoring, with the options of the command line.
- `/*@id*/` marks its position, or `/*[id*/` and `/*]id*/` its selection.
- `// LIMITATION <id> <reason>` lets that attack change what the program does, because a [limitation](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/limitations.md) covers it.
  The result must still compile.
- `// MAIN` names the class to run, or `module:<module>/<class>`, when it is not `Main`; `// JAVAC` gives options for the compiler.
- `//// FILE <path>` starts a file; what comes before the first one is `Main.java`.
  A program with a `pom.xml` or `settings.gradle` is built with Maven or Gradle.

A program must compile, end with exit code 0, and print what it observes, the same every time.
It runs in a JVM of its own, in its directory; it may keep a file in the directory around that, which the changed program sees too.

Leave out:

- Programs that use the network, a library, or files anywhere else.
- Code of other projects, because of its license.
- Attacks on `--commit` and the MCP server, which the runner does not try; `CommitTests` and `McpServerTests` do.
- Programs that repeat another one exactly.

Every behavior change that a pass finds also gets a test case of its own, which explains the hazard and runs on every build.
