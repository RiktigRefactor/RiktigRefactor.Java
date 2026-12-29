---
name: riktig-java
description: Use when renaming, extracting, inlining, or moving Java code. riktig-java makes behavior-preserving refactorings, or refuses.
---

# riktig-java

For the refactorings below, prefer this tool over editing by hand.
It checks that the change preserves behavior, and refuses when it cannot; a hand edit might change behavior.
Every refactoring is experimental: it might change behavior in cases that nobody has found yet.
So every command needs `--experimental`; without it the tool refuses with `experimental-refactoring`.
Review the diff and run the tests after using one.

Where `riktig-java` is not installed but npm is, run it as `npx -y riktig-java`.

## Refactorings

| Command | Location | What it does |
| --- | --- | --- |
| `rename --new-name NAME [--allow-dynamic-access]` | cursor | Renames a symbol and every reference to it across the workspace. |
| `extract-iife` | range | Wraps an expression or whole statements of one block in an immediately-invoked lambda. |
| `extract-method --new-name NAME` | range | Moves an expression or whole statements of one block into a new private method, and calls it there. |
| `move-static-member --target QUALIFIED.NAME` | cursor on the member | Moves a static method or field to another class or record in the workspace, and rewrites every reference. |
| `make-method-static [--receiver-name NAME]` | cursor on the method name or a call | Makes an instance method static, taking its receiver as the first parameter. |
| `convert-to-instance-method --receiver PARAMETER` | cursor on the method name | Makes a static method an instance method of the class of its parameter `PARAMETER`. |
| `extract-constant --new-name NAME` | range on the literal | Moves a number, character, boolean or string literal to a new `static final` field; other copies of the literal are replaced only when named with `--also` or `--also-selection-pattern`. |
| `extract-variable --new-name NAME` | range on the expression | Assigns an expression to a new local just before its statement and uses the local in its place; other copies are replaced only when named with `--also` or `--also-selection-pattern`. |
| `inline-variable` | cursor on the variable or a use | Replaces the uses of a local with its initializer, when that is a literal or an expression of literals and never-reassigned locals that cannot throw. |
| `inline-function` | cursor on the call's name | Replaces a call of a static method with its body, assigning the arguments to locals named after the parameters. |
| `remove-dead-assignment` | cursor on the statement | Deletes an assignment or declaration of a local that is never read. |
| `remove-unused-import` | cursor on the import's line | Deletes an import that nothing depends on. |
| `introduce-guard-clause` | cursor on `if` | Un-nests an `if` that ends a void method, constructor or loop body by leaving early. |
| `return-from-each-branch` | cursor on `if` | Replaces `x = v;` at the end of each branch with `return v;`, when `return x;` follows. |
| `replace-parameter-with-value` | cursor on the parameter | Drops a parameter that every call passes the same literal, and assigns the literal to a local at the start of the method. |
| `unroll-loop` | cursor on the loop | Replaces a counting `for` over integer literals, or an enhanced `for` over an array of literals, with one block per iteration. |
| `replace-duplicate-method --keep-at LINE:COLUMN [--keep-file FILE]` | cursor on the duplicate to delete | Points every reference to the duplicate to the identical method at `--keep-at`, and deletes the duplicate. |
| `extract-object-from-arguments --parameters NAME,NAME --type-name NAME [--parameter-name NAME]` | cursor on the method name | Groups parameters into a new nested record and updates every call. |
| `change-comment --new-text TEXT` | range on one whole comment | Replaces a comment with `TEXT`, which has its delimiters; `--new-text -` reads it from stdin. |
| `remove-comment` | range on one whole comment | Deletes a comment and the lines or whitespace that it leaves behind. |

One whole comment is a block comment, or all `//` comments on consecutive lines in one column, where only the first may have code before it.
The tool proves that a changed comment leaves the program the same, not that its text is true.

## When to refactor

Use the tool for every change that one of these refactorings covers, also when the edit looks easy.
Refactor for a reason: to make the next change easy, to make code testable, or to understand it.
Take small steps, and when the user asked only for a fix or a feature, make only the refactorings that it needs.

| You want to | Use |
| --- | --- |
| Say what something is | `rename`, `extract-variable`, `extract-constant` |
| Shorten a long method | `extract-method`, after `extract-iife` where it is refused |
| Test one part of a method | `extract-method`, then `make-method-static` if it needs no object |
| Put behavior where its data is | `make-method-static`, `move-static-member`, `convert-to-instance-method` |
| Remove duplication | `replace-duplicate-method`, `extract-constant` |
| Simplify a signature | `extract-object-from-arguments`, `replace-parameter-with-value` |
| Untangle conditions | `introduce-guard-clause`, `return-from-each-branch` |
| Specialize code for one case, then simplify it | `inline-function`, `unroll-loop` |
| Remove a needless layer | `inline-function`, `inline-variable` |
| Correct or drop a comment | `change-comment`, `remove-comment` |
| Remove code that does nothing | `remove-dead-assignment`, `remove-unused-import` |

See [when and why to refactor](https://github.com/RiktigRefactor/RiktigRefactor.Spec/blob/main/refactorings/when-and-why.md) for when to leave the code alone.

## Locations

```shell
riktig-java rename --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17 --new-name total
riktig-java extract-iife --experimental --workspace . --file src/main/java/shop/Order.java --range 12:19-12:30
```

`--workspace` is the directory of a Maven or Gradle build; without a build file, its `.java` files are compiled together against the JDK alone.
Some directories are an error that names the directory to give instead: such as sources of a project, or a module that other modules use.
Opening a workspace runs its build, also for a preview, and so the code of its build scripts and plugins: use the tool only on code that the user would build.
The first call takes as long as that build; later ones use its result again until the build files change.
A workspace that does not build is refused.
Files that contain Unicode escapes (`\uXXXX`) are refused too.
Lines and columns are 1-based; columns count Unicode scalar values.
In a range, the end is just after the selection.
Always pass `--selection-pattern`.
It is important to specify accurately the thing to be refactored: serious mistakes have been made by getting this wrong.
A wrong location can still succeed, preserving behavior while changing the wrong code.
Line and column numbers are easy to get wrong.
In `--selection-pattern`, give a regex for the code you intend to change: the whole identifier or keyword for a cursor, or the whole selection for a range.
Write it from what you mean to change, not by reading back what is at your line and column, or it checks nothing.
To say which occurrence you mean, include the surrounding code and put a group around the target, as in `var (count) = 0;`.
Prefer to leave out the line and column: with a group around the target, the tool finds it, and refuses unless the regex matches exactly one place in the file.
If you do give the line and column, they point at the target, not at the surrounding code.
Use only one capturing group; write any others as `(?:...)`.
Escape regex characters such as `(`, `.` and `[`.
If the call is refused for a mismatch, correct the line and column or leave them out; do not loosen the regex to something like `.*`.

```shell
riktig-java rename --experimental --workspace . --file src/main/java/shop/Order.java --selection-pattern 'int (total) =' --new-name sum
```

## Results

By default the command prints a diff and writes nothing; `--apply` writes the files, and `--json` prints the result as JSON.
`--commit-message` prints a suggested commit message.
`--commit` applies the change and commits only the edited files with that message.
The exit code is 0 on success, 1 on a refusal, 2 on an error such as an unknown file, and 3 when `--commit` applied the change but git made no commit.

A refusal has a code, a message, and sometimes a suggestion; `riktig-java explain-refusal CODE` says more.
Change the selection or the code as it says, then retry.
Do not make the same change by hand to get around a refusal without telling the user that it is not verified.

## Warnings

A success can carry warnings; tell the user about them.
`visible-outside-workspace` means that code outside the workspace could be using what was renamed, removed, moved or given another signature, and was not updated.
`comment-lost` means that a comment was dropped.
`link-not-updated` means that a reference in a documentation comment, such as `{@link #name()}`, no longer finds its declaration; correct it.
`framework-may-use` means that the declaration has an annotation of a library, so a framework may no longer find or run it: a test method that becomes static, for example, no longer runs in JUnit.
`tool-may-read-comment` means that a linter, formatter or other tool may read the old or the new comment; run that tool.

## Commits

Commit refactorings separately from behavior changes, with the whole message, trailers included.
On the command line, `--commit` does that: it applies, then commits only the edited files.
It refuses with `uncommitted-changes`, and writes nothing, while a file that it would edit, or another file that the workspace is built from, has changes that are not committed.
When git makes no commit, the change stays applied and staged, with the warning `commit-failed` and exit code 3.
`--commit-message` prints the message without committing.
Its prefix is `! r` when the result relied on an `allow...` option, or warned that something may break, so behavior may change; keep that prefix, and tell the user.
With `. r` and the line `Code outside the workspace may be affected`, the change is safe in the workspace; keep the line, and tell the user.
An MCP result has it as `commit`: its `subject`, `body` and `trailer`.

## MCP

`riktig-java mcp` is a Model Context Protocol server with the same refactorings as tools, such as `extract_method`; `--new-name` is `newName` in `options`.

## Reporting a problem

Report output that changes behavior or does not compile, a crash, or a refusal that looks wrong or whose next step did not help.
Cut the case down to a small standalone program without the user's code, fill in the draft that `riktig-java report-issue` prints, show the user exactly what would be sent, and file it only with their explicit consent.

## Background

- Problem: an AI agent that does not know riktig-java edits by hand, which can silently change behavior.
- Tried: modeling this file on the SKILL.md of the C# and Python tools, with each command and option checked against this tool's command line.
- Result: not yet known how well agents follow it.
- Problem: agents miscount lines and columns, and did not know when to refactor.
- Tried: the specification's words on selection patterns, and its table of goals cut to the refactorings of this tool.
- Result: not yet known.
