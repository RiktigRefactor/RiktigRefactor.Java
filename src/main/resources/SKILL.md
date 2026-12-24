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

## Refactorings

| Command | Location | What it does |
| --- | --- | --- |
| `rename --new-name NAME [--allow-dynamic-access]` | cursor | Renames a symbol and every reference to it across the workspace. |
| `extract-iife` | range | Wraps an expression or whole statements of one block in an immediately-invoked lambda. |
| `extract-method --new-name NAME` | range | Moves an expression or whole statements of one block into a new private method, and calls it there. |
| `move-static-member --target QUALIFIED.NAME` | cursor on the member | Moves a static method or field to another class or record in the workspace, and rewrites every reference. |
| `make-method-static [--receiver-name NAME]` | cursor on the method name or a call | Makes an instance method static, taking its receiver as the first parameter. |
| `convert-to-instance-method --receiver PARAMETER` | cursor on the method name | Makes a static method an instance method of the class of its parameter `PARAMETER`. |
| `extract-constant --new-name NAME` | range on the literal | Moves a number, character, boolean or string literal to a new `static final` field; other copies of the literal are not replaced. |
| `extract-variable --new-name NAME` | range on the expression | Assigns an expression to a new local just before its statement and uses the local in its place; other copies are not replaced. |
| `inline-variable` | cursor on the variable or a use | Replaces the uses of a local with its initializer, when that is a literal or an expression of literals and never-reassigned locals that cannot throw. |
| `inline-function` | cursor on the call's name | Replaces a call of a static method with its body, assigning the arguments to locals named after the parameters. |
| `remove-dead-assignment` | cursor on the statement | Deletes an assignment or declaration of a local that is never read. |
| `remove-unused-import` | cursor on the import's line | Deletes an import that nothing depends on. |
| `introduce-guard-clause` | cursor on `if` | Un-nests an `if` that ends a void method, constructor or loop body by leaving early. |
| `return-from-each-branch` | cursor on `if` | Replaces `x = v;` at the end of each branch with `return v;`, when `return x;` follows. |
| `replace-parameter-with-value` | cursor on the parameter | Drops a parameter that every call passes the same literal, and assigns the literal to a local at the start of the method. |
| `unroll-loop` | cursor on the loop | Replaces a counting `for` over integer literals, or an enhanced `for` over an array of literals, with one block per iteration. |
| `replace-duplicate-method --keep-at LINE:COLUMN [--keep-file FILE]` | cursor on the duplicate to delete | Points every reference to the duplicate to the identical method at `--keep-at`, and deletes the duplicate. |
| `extract-object-from-arguments --parameters NAME,NAME --type-name NAME --parameter-name NAME` | cursor on the method name | Groups parameters into a new nested record and updates every call. |

## Locations

```shell
riktig-java rename --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17 --new-name total
riktig-java extract-iife --experimental --workspace . --file src/main/java/shop/Order.java --range 12:19-12:30
```

`--workspace` is a directory whose `.java` files are compiled together against the JDK alone.
It does not read Maven or Gradle builds yet, so code that depends on libraries is refused, and so is a workspace that does not compile.
Files that contain Unicode escapes (`\uXXXX`) are refused too.
Lines and columns are 1-based; columns count Unicode scalar values.
In a range, the end is just after the selection.
Line and column numbers are easy to get wrong, and a wrong location can still succeed, preserving behavior while changing the wrong code.
Check the diff changes the code you meant before passing `--apply`.

## Results

By default the command prints a diff and writes nothing; `--apply` writes the files, and `--json` prints the result as JSON.
`--commit-message` prints a suggested commit message.
The exit code is 0 on success, 1 on a refusal, and 2 on an error such as an unknown file.

A refusal has a code, a message, and sometimes a suggestion; the codes are listed at <https://github.com/RiktigRefactor/RiktigRefactor.Java/blob/main/refusal-codes.md>.
Change the selection or the code as it says, then retry.
Do not make the same change by hand to get around a refusal without telling the user that it is not verified.

## Warnings

A success can carry warnings; tell the user about them.
`visible-outside-workspace` means that code outside the workspace could be using what was renamed, removed, moved or given another signature, and was not updated.
`comment-lost` means that a comment was dropped.

## Commits

Commit refactorings separately from behavior changes.

## Background

- Problem: an AI agent that does not know riktig-java edits by hand, which can silently change behavior.
- Tried: modeling this file on the SKILL.md of the C# and Python tools, with each command and option checked against this tool's command line.
- Result: not yet known how well agents follow it.
