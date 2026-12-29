# RiktigRefactor.Java

**Safe refactoring, built for AI agents.**

[![Build and test](https://github.com/RiktigRefactor/RiktigRefactor.Java/actions/workflows/build-and-test.yml/badge.svg)](https://github.com/RiktigRefactor/RiktigRefactor.Java/actions/workflows/build-and-test.yml)
![Status: early development](https://img.shields.io/badge/status-early%20development-orange)
[![npm](https://img.shields.io/npm/v/riktig-java)](https://www.npmjs.com/package/riktig-java)

Built on the JDK's compiler API (`javax.tools` and `com.sun.source`).
*Riktig* (Swedish/Norwegian) means correct.

RiktigRefactor is a family of refactoring tools that always preserve behavior, including in weird edge cases, in untested code, and in very large and complicated code.<!-- include: https://raw.githubusercontent.com/RiktigRefactor/.github/main/profile/about.include.md -->
The bar: select an arbitrary chunk in the middle of a 10,000-line method, extract a new method, and ship to production without worry.

When Riktig cannot prove a transformation is safe, it refuses with a clear reason instead of guessing.<!-- endInclude -->

This is the Java implementation of the [RiktigRefactor specification](https://github.com/RiktigRefactor/riktigrefactor.spec).

<!-- toc -->
## Contents

  * [Install](#install)
  * [What it can do](#what-it-can-do)
    * [Rename](#rename)
    * [Extract Non-capturing Lambda / IIFE](#extract-non-capturing-lambda--iife)
    * [Extract Method](#extract-method)
    * [Make Method Static](#make-method-static)
    * [Move Static Member](#move-static-member)
    * [Convert Static Method to Instance Method](#convert-static-method-to-instance-method)
    * [Remove Unused Import](#remove-unused-import)
    * [Extract Constant](#extract-constant)
    * [Return from Each Branch](#return-from-each-branch)
    * [Remove Dead Assignment](#remove-dead-assignment)
    * [Introduce Guard Clause](#introduce-guard-clause)
    * [Extract Variable](#extract-variable)
    * [Replace Parameter with Value](#replace-parameter-with-value)
    * [Inline Variable](#inline-variable)
    * [Unroll Loop](#unroll-loop)
    * [Inline Function](#inline-function)
    * [Replace Duplicate Method](#replace-duplicate-method)
    * [Extract Object from Arguments](#extract-object-from-arguments)
    * [Change Comment](#change-comment)
    * [Remove Comment](#remove-comment)
  * [Using it](#using-it)
  * [Java version](#java-version)
  * [Reporting issues](#reporting-issues)
  * [Building and testing](#building-and-testing)<!-- endToc -->

## Install

```shell
npm install --global riktig-java
riktig-java skill
```

Or run it without installing: `npx -y riktig-java skill`.

No JDK is needed: npm installs a Java runtime for Linux (glibc), macOS or Windows, on x64 or arm64.
Set `RIKTIG_JAVA` to the `java` program of a JDK 25 or later to run it on that one instead.

The releases so far are all prereleases.

You can also install without npm: download the jar from the [releases page](https://github.com/RiktigRefactor/RiktigRefactor.Java/releases) and run it with Java 25, as `java -jar riktigrefactor-java-VERSION.jar`; the examples call that `riktig-java`.

## What it can do

The tool has these refactorings:

| Refactoring | Status |
| --- | :-: |
| [Rename](docs/rename.md) | 🟡 |
| [Extract Non-capturing Lambda / IIFE](docs/extract-iife.md) | 🟡 |
| [Extract Method](docs/extract-method.md) | 🟡 |
| [Make Method Static](docs/make-method-static.md) | 🟡 |
| [Move Static Member](docs/move-static-member.md) | 🟡 |
| [Convert to Instance Method](docs/convert-static-method-to-instance-method.md) | 🟡 |
| [Extract Object from Arguments](docs/extract-object-from-arguments.md) | 🟡 |
| [Replace Duplicate Method](docs/replace-duplicate-method.md) | 🟡 |
| [Replace Parameter with Value](docs/replace-parameter-with-value.md) | 🟡 |
| [Return from Each Branch](docs/return-from-each-branch.md) | 🟡 |
| [Unroll Loop](docs/unroll-loop.md) | 🟡 |
| [Extract Constant](docs/extract-constant.md) | 🟡 |
| [Extract Variable](docs/extract-variable.md) | 🟡 |
| [Inline Function](docs/inline-function.md) | 🟡 |
| [Inline Variable](docs/inline-variable.md) | 🟡 |
| [Remove Dead Assignment](docs/remove-dead-assignment.md) | 🟡 |
| [Remove Unused Import](docs/remove-unused-import.md) | 🟡 |
| [Introduce Guard Clause](docs/introduce-guard-clause.md) | 🟡 |
| [Change Comment](docs/change-comment.md) | 🟡 |
| [Remove Comment](docs/change-comment.md) | 🟡 |
| Move to Module Level | N/A: Java has no module-level functions; use Move Static Member |
| Move to Module | N/A: Java has no modules of functions; use Move Static Member |
| Extract Generator | N/A: Java has no generator functions |

✅ available · 🚧 in development · 🟡 experimental: may change behavior of your program · ❌ not yet · N/A does not apply to Java

Every refactoring is experimental, so each command needs `--experimental`.

### Rename

Rename renames a symbol and every reference to it across the workspace.

#### Before

<!-- snippet: rename-before -->
<a id='snippet-rename-before'></a>
```java
class Order {
    int qty;

    int total() {
        return qty * 2;
    }
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L9-L18' title='Snippet source file'>snippet source</a> | <a href='#snippet-rename-before' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

#### After

<!-- snippet: rename-after -->
<a id='snippet-rename-after'></a>
```java
class Order {
    int quantity;

    int total() {
        return quantity * 2;
    }
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L22-L31' title='Snippet source file'>snippet source</a> | <a href='#snippet-rename-after' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

See more details in [docs/rename.md](docs/rename.md).

### Extract Non-capturing Lambda / IIFE

Extract Non-capturing Lambda / IIFE wraps a selected expression, or whole statements of one block, in an immediately-invoked lambda.

#### Before

<!-- snippet: extract-iife-before -->
<a id='snippet-extract-iife-before'></a>
```java
int total = price * qty + 1;
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L36-L38' title='Snippet source file'>snippet source</a> | <a href='#snippet-extract-iife-before' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

#### After

<!-- snippet: extract-iife-after -->
<a id='snippet-extract-iife-after'></a>
```java
int total = ((java.util.function.IntBinaryOperator) (priceArg, qtyArg) -> priceArg * qtyArg)
                .applyAsInt(price, qty)
        + 1;
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L45-L49' title='Snippet source file'>snippet source</a> | <a href='#snippet-extract-iife-after' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

See more details in [docs/extract-iife.md](docs/extract-iife.md).

### Extract Method

Extract Method moves a selected expression, or whole statements of one block, into a new private method, and calls it where the selection was.

#### Before

<!-- snippet: extract-method-before -->
<a id='snippet-extract-method-before'></a>
```java
class Order {
    int total(int price, int qty) {
        int total = price * qty + 1;
        return total;
    }
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L55-L63' title='Snippet source file'>snippet source</a> | <a href='#snippet-extract-method-before' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

#### After

<!-- snippet: extract-method-after -->
<a id='snippet-extract-method-after'></a>
```java
class Order {
    int total(int price, int qty) {
        int total = subtotal(price, qty) + 1;
        return total;
    }

    private static int subtotal(int price, int qty) {
        return price * qty;
    }
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L67-L79' title='Snippet source file'>snippet source</a> | <a href='#snippet-extract-method-after' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

See more details in [docs/extract-method.md](docs/extract-method.md).

### Make Method Static

Make Method Static turns an instance method into a static method of the same class that takes the receiver as its first parameter.

#### Before

<!-- snippet: make-method-static-before -->
<a id='snippet-make-method-static-before'></a>
```java
class Order {
    int price;

    int total(int qty) {
        return price * qty;
    }
}

int use(Order order) {
    int t = order.total(3);
    return t;
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L83-L97' title='Snippet source file'>snippet source</a> | <a href='#snippet-make-method-static-before' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

#### After

<!-- snippet: make-method-static-after -->
<a id='snippet-make-method-static-after'></a>
```java
class Order {
    int price;

    static int total(Order order, int qty) {
        return order.price * qty;
    }
}

int use(Order order) {
    int t = Order.total(order, 3);
    return t;
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L101-L115' title='Snippet source file'>snippet source</a> | <a href='#snippet-make-method-static-after' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

See more details in [docs/make-method-static.md](docs/make-method-static.md).

### Move Static Member

Move Static Member moves a static method or field to another class or record in the workspace, and rewrites every reference to name the target.

#### Before

<!-- snippet: move-static-member-before -->
<a id='snippet-move-static-member-before'></a>
```java
class Order {
    int price;

    static int total(Order order, int qty) {
        return order.price * qty;
    }
}

class Pricing {}

int use(Order order) {
    int t = Order.total(order, 3);
    return t;
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L119-L135' title='Snippet source file'>snippet source</a> | <a href='#snippet-move-static-member-before' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

#### After

<!-- snippet: move-static-member-after -->
<a id='snippet-move-static-member-after'></a>
```java
class Order {
    int price;
}

class Pricing {
    static int total(Order order, int qty) {
        return order.price * qty;
    }
}

int use(Order order) {
    int t = Pricing.total(order, 3);
    return t;
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L139-L155' title='Snippet source file'>snippet source</a> | <a href='#snippet-move-static-member-after' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

See more details in [docs/move-static-member.md](docs/move-static-member.md).

### Convert Static Method to Instance Method

Convert Static Method to Instance Method is the inverse of Make Method Static: a parameter of a static method becomes the receiver.

#### Before

<!-- snippet: convert-to-instance-method-before -->
<a id='snippet-convert-to-instance-method-before'></a>
```java
class Order {
    int price;
}

class Pricing {
    static int total(Order order, int qty) {
        return order.price * qty;
    }
}

int use(Order order) {
    int t = Pricing.total(order, 3);
    return t;
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L159-L175' title='Snippet source file'>snippet source</a> | <a href='#snippet-convert-to-instance-method-before' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

#### After

<!-- snippet: convert-to-instance-method-after -->
<a id='snippet-convert-to-instance-method-after'></a>
```java
class Order {
    int price;

    int total(int qty) {
        return price * qty;
    }
}

class Pricing {}

int use(Order order) {
    int t = order.total(3);
    return t;
}
```
<sup><a href='/src/test/java/io/github/riktigrefactor/java/docs/ReadmeExamples.java#L179-L195' title='Snippet source file'>snippet source</a> | <a href='#snippet-convert-to-instance-method-after' title='Start of snippet'>anchor</a></sup>
<!-- endSnippet -->

See more details in [docs/convert-static-method-to-instance-method.md](docs/convert-static-method-to-instance-method.md).

### Remove Unused Import

Remove Unused Import deletes an import declaration that nothing depends on, and refuses when it is in use or a documentation comment may refer to it.

#### Before

```java
import java.util.ArrayList;
import lib.Util;
```

#### After

```java
import java.util.ArrayList;
```

See more details in [docs/remove-unused-import.md](docs/remove-unused-import.md).

### Extract Constant

Extract Constant moves a number, character, boolean or string literal to a `static final` field in the innermost class, and names the field in place of the literal.

#### Before

```java
int total = qty * 25;
```

#### After

```java
static final int PRICE = 25;
// ...
int total = qty * PRICE;
```

Other occurrences of the same literal can be replaced in the same step, each named with `--also`.
See more details in [docs/extract-constant.md](docs/extract-constant.md).

### Return from Each Branch

Return from Each Branch replaces `x = v;` at the end of each `if` / `else` branch with `return v;`, when `return x;` follows.

#### Before

```java
int result = 0;
if (flag) {
    result = 1;
} else {
    result = 2;
}
return result;
```

#### After

```java
int result = 0;
if (flag) {
    return 1;
} else {
    return 2;
}
```

See more details in [docs/return-from-each-branch.md](docs/return-from-each-branch.md).

### Remove Dead Assignment

Remove Dead Assignment deletes an assignment or declaration of a local that is never read, when the value has no effect.

#### Before

```java
int used = 2;
int unused = used + 40;
```

#### After

```java
int used = 2;
```

See more details in [docs/remove-dead-assignment.md](docs/remove-dead-assignment.md).

### Introduce Guard Clause

Introduce Guard Clause turns `if (c) { A }` that ends a void method, constructor or loop body into `if (!c) { return; } A` (`continue` in a loop).

#### Before

```java
if (polite) {
    greet();
}
```

#### After

```java
if (!polite) {
    return;
}
greet();
```

See more details in [docs/introduce-guard-clause.md](docs/introduce-guard-clause.md).

### Extract Variable

Extract Variable assigns a selected expression to a new local variable declared just before its statement, when evaluating it earlier cannot be observed.

#### Before

```java
return price * qty + shipping;
```

#### After

```java
int subtotal = price * qty;
return subtotal + shipping;
```

Other occurrences of the expression are not replaced.
See more details in [docs/extract-variable.md](docs/extract-variable.md).

### Replace Parameter with Value

Replace Parameter with Value drops a parameter that every call passes the same literal for, and assigns the literal to a local of the same name at the start of the method.

#### Before

```java
static int shift(int value, int offset) { return value + offset; }
// ... shift(10, -3) ... shift(1, -3)
```

#### After

```java
static int shift(int value) {
    int offset = -3;
    return value + offset;
}
// ... shift(10) ... shift(1)
```

Methods that are overridden, overload-ambiguous after the change, or used through a method reference are refused.
See more details in [docs/replace-parameter-with-value.md](docs/replace-parameter-with-value.md).

### Inline Variable

Inline Variable replaces every use of a local variable with its initializer, and deletes the declaration, when the initializer is a literal or an expression of literals and never-reassigned locals that cannot throw.

#### Before

```java
int base = 2 + 3;
int scaled = base * 4;
```

#### After

```java
int scaled = (2 + 3) * 4;
```

See more details in [docs/inline-variable.md](docs/inline-variable.md).

### Unroll Loop

Unroll Loop replaces a counting `for` loop over integer literals, or an enhanced `for` over an array creation of literals, by one block per iteration.

#### Before

```java
for (String word : new String[] {"a", "b"}) {
    out.add(word);
}
```

#### After

```java
{
    String word = "a";
    out.add(word);
}
{
    String word = "b";
    out.add(word);
}
```

See more details in [docs/unroll-loop.md](docs/unroll-loop.md).

### Inline Function

Inline Function replaces a call of a static method with the method's body, assigning the arguments to locals named after the parameters.

#### Before

```java
int result = sum(3, 4) * 2;
```

#### After

```java
int a = 3;
int b = 4;
int result = (a + b) * 2;
```

Methods that are not static, return early, or use names that mean something else at the call are refused.
See more details in [docs/inline-function.md](docs/inline-function.md).

### Replace Duplicate Method

Replace Duplicate Method points every reference to a duplicate method at an identical method of the same class, and deletes the duplicate.

#### Before

```java
static int factorial(int n) { return n <= 1 ? 1 : n * factorial(n - 1); }
static int fact(int k) { return k <= 1 ? 1 : k * fact(k - 1); }
// ... fact(4) ...
```

#### After

```java
static int factorial(int n) { return n <= 1 ? 1 : n * factorial(n - 1); }
// ... factorial(4) ...
```

Methods in different classes, overridable methods, and methods whose names bind differently are refused.
See more details in [docs/replace-duplicate-method.md](docs/replace-duplicate-method.md).

### Extract Object from Arguments

Extract Object from Arguments groups some parameters of a method into a new nested record, declared after the method.
The method gets a record parameter and copies its components into locals of the old parameter names, and every call builds the record.

#### Before

```java
static int area(int scale, int width, int height) {
    return scale * width * height;
}
// call: area(2, 3, 4)
```

#### After

```java
static int area(int scale, Size size) {
    int width = size.width();
    int height = size.height();
    return scale * width * height;
}

record Size(int width, int height) {}
// call: area(2, new Size(3, 4))
```

See more details in [docs/extract-object-from-arguments.md](docs/extract-object-from-arguments.md).

### Change Comment

Change Comment replaces a comment with another one, and proves that the program stays the same.
The tool makes no claim that the new text is true.

#### Before

```java
// get the rows
// and sort them
rows.sort(byLength);
```

#### After

```java
// Ties keep their order.
rows.sort(byLength);
```

See more details in [docs/change-comment.md](docs/change-comment.md).

### Remove Comment

Remove Comment deletes a comment, with the lines or the whitespace that it leaves behind, and proves that the program stays the same.

#### Before

```java
return rows.getLast(); // last one
```

#### After

```java
return rows.getLast();
```

See more details in [docs/change-comment.md](docs/change-comment.md).

## Using it

This is an early preview. See [Install](#install) for how to get it.
Opening a workspace runs its Maven or Gradle build, also for a preview and for `doctor`.
A build runs code that the project and its plugins choose, with your permissions, so use the tool only on code that you would build.
The build tells the tool how the code is compiled; it runs in a copy, so what it writes and commits there does not change your project (see [the workspace](docs/command-line.md#the-workspace)).

```shell
riktig-java rename --experimental --workspace . --file src/main/java/shop/Order.java --at 12:17 --new-name total
```

`riktig-java install` prints instructions for your AI agent to install a `riktig-java` skill, so it knows to use the tool; give them to your agent.
The skill runs `riktig-java skill`, which prints the instructions for AI agents (`SKILL.md`) that match the installed version.

`riktig-java mcp` is a [Model Context Protocol](https://modelcontextprotocol.io/) server.
To set it up, add this to your MCP client's configuration, as below; see [the MCP server](docs/mcp.md) for more.

```json
{ "mcpServers": { "riktig-java": { "command": "npx", "args": ["-y", "riktig-java", "mcp"] } } }
```

`riktig-java doctor --workspace .` checks that the tool can refactor in a workspace, and tells you what is missing.

See [the command line](docs/command-line.md) for the options, exit codes and refusal codes.

## Java version

The tool targets Java 25, the newest JDK available where it is developed, and analyzes code as the running JDK's compiler does.
The specification asks for the latest stable language version; moving to it is planned.

## Reporting issues

Report a problem at [github.com/RiktigRefactor/RiktigRefactor.Java/issues/new/choose](https://github.com/RiktigRefactor/RiktigRefactor.Java/issues/new/choose): changed behavior or output that does not compile, a refusal that looks wrong or whose suggested next step did not help, or a crash.
Run `riktig-java report-issue` to print a draft issue body with the version and environment filled in.
It sends nothing, so you decide what leaves your machine.
Cut the case down to a small standalone program, leave out code you may not share, and file the draft with `gh issue create --repo RiktigRefactor/RiktigRefactor.Java --title "..." --body-file FILE`.
An AI agent should show you the complete text and file it only with your approval.

## Building and testing

```shell
./build-and-test
```

For more information, see [CONTRIBUTING.md](CONTRIBUTING.md).

`./release` starts a publishing workflow on GitHub, which publishes what `main` on `origin` holds, not your local commits (see [publishing to npm](CONTRIBUTING.md#publishing-to-npm)):

```shell
./release 1.2.3       # a release
./release prerelease  # a prerelease
```

It needs a GitHub login: run `mise exec -- gh auth login` once.
