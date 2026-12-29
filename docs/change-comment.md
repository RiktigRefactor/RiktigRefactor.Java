# Change Comment and Remove Comment

These refactorings are [experimental](command-line.md): they need `--experimental`.

Change Comment replaces a comment with another one, and Remove Comment deletes it; both prove that the program stays the same.
The tool makes no claim that the new text is true, or that the old comment was not needed.
See the [specification's page](https://github.com/RiktigRefactor/RiktigRefactor.Spec/blob/main/refactorings/change-comment.md).

## Before

```java
static String widest(List<String> rows) {
    // get the rows
    // and sort them

    // sort rows by length
    rows.sort(Comparator.comparing(String::length));
    return rows.getLast(); // last one
}
```

## After

Change Comment of the first comment to `// Ties keep their order.`, and Remove Comment of the other two:

```java
static String widest(List<String> rows) {
    // Ties keep their order.

    rows.sort(Comparator.comparing(String::length));
    return rows.getLast();
}
```

## One whole comment

The range is exactly one whole comment, which is one of these:

- A block comment, `/* … */` or `/** … */`.
- All `//` comments, or all `///` comments (Markdown Javadoc), on consecutive lines that start in the same column, where only the first may have code before it.
  So comments after code on consecutive lines are separate.
  A banner such as `////////` belongs to the `//` comments.
- One line that [another tool](#comments-that-other-tools-read) or [JBang](#comments-that-change-the-program) reads, so `// NOSONAR` between two other lines makes three comments.

A range that covers less or more is refused, and the refusal shows the whole comment at its start.
To drop only some lines, use Change Comment with all of it, and give the lines that stay.

## Layout

Change Comment puts the new text where the old comment was.
Its further lines lose the indentation that they have in common, and start in the column of the comment; those of a block comment get one more space where they all start with `*`.
Line breaks become those of the file.

Remove Comment deletes what the comment leaves behind:

- A comment alone on its lines goes with those lines.
  Of the blank lines before and after it, only the larger group stays, and none at the start or the end of the file.
- A comment after code goes with the whitespace before it.
- A comment before the code of its line goes with the whitespace after it.
- A comment inside code goes with the whitespace on both sides after `(` or `[` and before `)`, `]`, `;` or `,`.
  Otherwise it goes with the whitespace before it when there is whitespace on both sides; whitespace on one side only stays.
  One space stays where the code would otherwise be other code, as in `return/* the count */total;`.

## Why it preserves behavior

- The program compiles after the change, and the compiler reads the same tokens and the same syntax tree in the file.
- The same declarations are deprecated, and the other comments that change the program stay as they are.
- What the annotation processors of the build generate stays the same.
  They can read documentation comments, as that of Spring Boot does, so the tool runs them before and after the change, as for every other refactoring.

A program that reads its own source, or depends on [line numbers](https://github.com/RiktigRefactor/RiktigRefactor.Spec/blob/main/limitations.md#line-numbers-change), can notice the edit.

Removing or changing a documentation comment can add or remove a warning of `-Xdoclint` or `-Xlint`.
A warning is no reason to refuse, also where the build has `-Werror`, so such a build can fail.
The tool does not run `-Xdoclint` as the build does, and it does not run Error Prone, which reads some comments.

Unicode escapes in the new text are read as the compiler does.
One for a quote, a backslash, `*`, `/` or a line break is refused, since it could end the comment, and so is `\u` without four hexadecimal digits, which is an error also in a comment.

## Comments that change the program

An edit is refused (`comment-read-by-language`) when the old or the new comment is one of these, or when it makes or unmakes one.

| Comment | Read by | Source |
| --- | --- | --- |
| `/** @deprecated use total */` | javac, which marks the declaration in the class file | [JavaTokenizer](https://github.com/openjdk/jdk/blob/jdk-25-ga/src/jdk.compiler/share/classes/com/sun/tools/javac/parser/JavaTokenizer.java) |
| `/// @deprecated use total` | a compiler that reads the tag in Markdown too, which javac 25 does not | [JEP 467](https://openjdk.org/jeps/467) |
| `/** @goal compile */` | the Maven Plugin Tools before version 4, for the descriptor of a plugin | [JavadocMojoAnnotation](https://github.com/apache/maven-plugin-tools/blob/maven-plugin-tools-3.15.1/maven-plugin-tools-java/src/main/java/org/apache/maven/tools/plugin/extractor/javadoc/JavadocMojoAnnotation.java) |
| `/** @plexus.component */` | Plexus, for the descriptor of a component | [QDoxComponentGleaner](https://github.com/codehaus-plexus/plexus-containers/blob/master/plexus-component-metadata/src/main/java/org/codehaus/plexus/metadata/gleaner/QDoxComponentGleaner.java) |
| `/*-{ return 1; }-*/` | GWT, as the body of a native method | [JsniMethodCollector](https://github.com/gwtproject/gwt/blob/main/dev/core/src/com/google/gwt/dev/javac/JsniMethodCollector.java) |
| `/*-[ return 1; ]-*/` | J2ObjC, as the body of a native method | [OcniExtractor](https://github.com/google/j2objc/blob/master/translator/src/main/java/com/google/devtools/j2objc/translate/OcniExtractor.java) |
| `//DEPS org.example:lib:1.0` | JBang, at the start of a line, as are its other directives | [Directives](https://github.com/jbangdev/jbang/blob/main/src/main/java/dev/jbang/source/parser/Directives.java) |
| `///usr/bin/env jbang "$0" "$@" ; exit $?` | the shell that runs the file, at the start of a line | [JBang](https://github.com/jbangdev/jbang/blob/main/src/main/java/dev/jbang/cli/Edit.java) |

- A tag counts at the start of a line of a documentation comment, and then all of the comment is refused.
- javac looks for `@deprecated` in every `/** … */` before a declaration, but annotation processors and other compilers see only the last documentation comment.
  So where one with such a tag is before a declaration, no other one is added, changed or removed there.
  Beside a Markdown one with a tag, no comment at all is, since two Markdown comments become one when nothing is between them.
- A build that makes code from other tags of documentation comments, as XDoclet did, is not known to the tool.

The JDK's compiler reads no other comments: it has no pragmas, and `-Xlint:fallthrough` takes no comment into account.

## Comments that other tools read

The program is the same without them, so the refactoring goes on, with the warning `tool-may-read-comment` when the old or the new comment looks like one of these.
They are found anywhere in a comment, as in `// why // NOSONAR`.
The tool does not know every such comment, so having no warning proves nothing.

| Comment | Read by | Source |
| --- | --- | --- |
| `// @formatter:off` | a formatter | [Eclipse and IntelliJ IDEA](https://www.jetbrains.com/help/idea/reformat-and-rearrange-code.html) |
| `// spotless:off` | a formatter | [Spotless](https://github.com/diffplug/spotless/blob/main/plugin-gradle/README.md) |
| `// MOE:begin_strip` | a formatter | [google-java-format](https://github.com/google/google-java-format/blob/master/core/src/main/java/com/google/googlejavaformat/java/JavaCommentsHelper.java) |
| `// CHECKSTYLE:OFF` | a linter | [Checkstyle](https://github.com/checkstyle/checkstyle/blob/master/src/main/java/com/puppycrawl/tools/checkstyle/filters/SuppressionCommentFilter.java) |
| `// CHECKSTYLE:SUPPRESS:MagicNumber` | a linter | [Checkstyle](https://github.com/checkstyle/checkstyle/blob/master/src/main/java/com/puppycrawl/tools/checkstyle/filters/SuppressWithNearbyCommentFilter.java) |
| `// SUPPRESS CHECKSTYLE MagicNumber` | a linter | [Checkstyle](https://github.com/checkstyle/checkstyle/blob/master/src/main/java/com/puppycrawl/tools/checkstyle/filters/SuppressWithNearbyCommentFilter.java) |
| `// CSOFF: MagicNumber` | a linter | [Checkstyle](https://github.com/checkstyle/checkstyle/blob/master/config/checkstyle-checks.xml) |
| `// @checkstyle MagicNumber (1 line)` | a linter | [Qulice](https://github.com/yegor256/qulice/blob/master/src/main/resources/com/qulice/checkstyle/checks.xml) |
| `/** @noinspection unused */` | a linter | [Checkstyle](https://github.com/checkstyle/checkstyle/blob/master/config/checkstyle-checks.xml) |
| `// fall through` | a linter | [Checkstyle](https://github.com/checkstyle/checkstyle/blob/master/src/main/java/com/puppycrawl/tools/checkstyle/checks/coding/FallThroughCheck.java) |
| `// NOPMD` | a linter | [PMD](https://github.com/pmd/pmd/blob/main/docs/pages/pmd/userdocs/suppressing_warnings.md) |
| `// CPD-OFF` | a linter | [PMD](https://github.com/pmd/pmd/blob/main/docs/pages/pmd/userdocs/cpd/cpd.md) |
| `/* count= */` | a linter | [Error Prone](https://errorprone.info/bugpattern/ParameterName) |
| `// skipcq: JAVA-W1000` | a linter | [DeepSource](https://deepsource.com/blog/releases-silence-issues-in-code) |
| `//-V6001` | a linter | [PVS-Studio](https://pvs-studio.com/en/docs/manual/0017/) |
| `//$NON-NLS-1$` | Eclipse | [Eclipse](https://github.com/eclipse-jdt/eclipse.jdt.core/blob/master/org.eclipse.jdt.core.compiler.batch/src/org/eclipse/jdt/internal/compiler/parser/Scanner.java) |
| `//$FALL-THROUGH$` | Eclipse | [Eclipse](https://github.com/eclipse-jdt/eclipse.jdt.core/blob/master/org.eclipse.jdt.core.compiler.batch/src/org/eclipse/jdt/internal/compiler/parser/Scanner.java) |
| `// noinspection unused` | an editor | [IntelliJ IDEA](https://www.jetbrains.com/help/idea/disabling-and-enabling-inspections.html) |
| `// language=JSON` | an editor | [IntelliJ IDEA](https://www.jetbrains.com/help/idea/using-language-injections.html) |
| `// <editor-fold desc="Totals">` | an editor | [IntelliJ IDEA](https://github.com/JetBrains/intellij-community/blob/master/platform/lang-impl/src/com/intellij/lang/customFolding/NetBeansCustomFoldingProvider.java) |
| `//region Totals` | an editor | [IntelliJ IDEA](https://github.com/JetBrains/intellij-community/blob/master/platform/lang-impl/src/com/intellij/lang/customFolding/VisualStudioCustomFoldingProvider.java) |
| `//GEN-BEGIN:initComponents` | an editor | [NetBeans](https://github.com/apache/netbeans/blob/master/java/java.guards/src/org/netbeans/modules/java/guards/JavaGuardedReader.java) |
| `// vim: set ts=4:` | an editor | [Vim](https://vimhelp.org/options.txt.html) |
| `// -*- mode: java -*-` | an editor | [Emacs](https://github.com/emacs-mirror/emacs/blob/master/doc/emacs/custom.texi) |
| `// NOSONAR` | a security scanner | [SonarQube](https://docs.sonarsource.com/sonarqube-server/latest/user-guide/issues/managing/) |
| `// nosemgrep` | a security scanner | [Semgrep](https://semgrep.dev/docs/ignoring-files-folders-code) |
| `// codeql[java/weak-crypto]` | a security scanner | [CodeQL](https://github.com/github/codeql/blob/main/shared/util/codeql/util/suppression/AlertSuppression.qll) |
| `// gitleaks:allow` | a security scanner | [Gitleaks](https://github.com/gitleaks/gitleaks) |
| `// pragma: allowlist secret` | a security scanner | [detect-secrets](https://github.com/Yelp/detect-secrets) |
| `// cspell:ignore riktig` | a spelling checker | [CSpell](https://cspell.org/docs/Configuration/document-settings) |
| `// codespell:ignore` | a spelling checker | [codespell](https://github.com/codespell-project/codespell) |
| `///CLOVER:OFF` | a coverage tool | [OpenClover](https://github.com/openclover/clover/blob/master/clover-core/src/main/java/org/openclover/core/instr/java/CloverTokenStreamFilter.java) |
| `// begin-snippet: total` | a documentation tool | [MarkdownSnippets](https://www.nuget.org/packages/MarkdownSnippets.Tool) |
| `// end-snippet` | a documentation tool | [MarkdownSnippets](https://www.nuget.org/packages/MarkdownSnippets.Tool) |
| `// tag::total[]` | a documentation tool | [Asciidoctor](https://docs.asciidoctor.org/asciidoc/latest/directives/include-tagged-regions/) |
| `// @start region="total"` | a documentation tool | [Snippets in Javadoc](https://openjdk.org/jeps/413) |
| `// [START total]` | a documentation tool | [snippet-bot](https://github.com/googleapis/repo-automation-bots/tree/main/packages/snippet-bot) |
| `//@ requires count > 0;` | a verifier | [OpenJML](https://github.com/OpenJML/OpenJML) |
| `/** @generated */` | a code generator | [Eclipse EMF](https://github.com/eclipse-emf/org.eclipse.emf/blob/master/plugins/org.eclipse.emf.codegen/src/org/eclipse/emf/codegen/jmerge/JControlModel.java) |
| `// @@protoc_insertion_point(class_scope:Total)` | a code generator | [Protocol Buffers](https://protobuf.dev/reference/java/java-generated/) |
| `// SPDX-License-Identifier: MIT` | a license scanner | [SPDX](https://spdx.dev/learn/handling-license-info/) |

A linter can also ask for any comment at all, such as one in an empty `catch` block.
`TODO` and the like, which editors list, are not recognized.

## What is refused

| Code | Reason |
| --- | --- |
| `not-one-whole-comment` | The range is not exactly one whole comment. |
| `new-text-not-one-comment` | The new text is empty, or would not be one whole comment in the file: it has a line that is no comment, ends early, is a `//` comment where code follows, joins a comment beside it, or has an invalid Unicode escape. |
| `comment-unchanged` | The comment has the new text already. |
| `comment-read-by-language` | The old or the new comment [changes the program](#comments-that-change-the-program), or the edit makes or unmakes another one that does. |
| `code-would-change` | The compiler would read other code, or UTF-8 can't hold the new text. |
| `unicode-escape` | The new text has a Unicode escape for a character that can end a comment, or the workspace has [one that the tool does not support](command-line.md#files). |
| `would-introduce-errors` | The result would not compile. |
| `generated-code` | The build generates the file, the file says that it is generated, or an annotation processor would generate other code. |
| `unsupported-place` | The comment is in the `module-info.java` of a build that compiles several parts. |

## Commit message

The [suggested message](command-line.md) starts with `. c`, for a change of comments only.
It names the member or type directly below the comment, or else the innermost one around it, or else the file.

## Command

```shell
riktig-java change-comment --experimental --workspace . --file src/main/java/shop/Rows.java --selection-pattern '(// get the rows\n    // and sort them)' --new-text '// Ties keep their order.'
riktig-java remove-comment --experimental --workspace . --file src/main/java/shop/Rows.java --selection-pattern '(// last one)'
```

`--new-text -` reads the new comment from stdin, as UTF-8, since not every shell can give an argument of several lines.
