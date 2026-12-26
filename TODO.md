# To do

## Bugs

Both break a build with `-Xlint:all -Werror` that passed before.
Extract Method, Extract IIFE and Move Static Member stay 🟡 until they are fixed.

- Extract Method and Extract IIFE repeat a deprecated, for-removal or raw type in the new signature or cast without the `@SuppressWarnings` that covered it.
  Example: with a `@Deprecated class OldType`, extract the second statement of `@SuppressWarnings("deprecation") OldType o = new OldType(); System.out.println(o.v);`.
  The same with `"removal"` and `@Deprecated(forRemoval = true)`, and with `"rawtypes"` on `Map m = new HashMap<String, String>();`.
- Move Static Member drops what the source class's `@SuppressWarnings` suppressed for the moved member.
  Example: move `static String usesOld() { return Legacy.old(); }`, where `old` is `@Deprecated`, out of a `@SuppressWarnings("deprecation") class Source`; likewise with `"removal"`, and with `"rawtypes"` and `"unchecked"` for raw `List` code.

## Remaining work

- Rename is marked ✅ in the README, but still needs `--experimental`, because it lacks two of the [requirements](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/correctness-and-refusal-principles.md#experimental-refactorings):
  - Its preconditions are not all allow-lists.
    `Rename.checkRenameable` accepts every kind of symbol that it does not name, and `Roles` and `DynamicAccess` list the names and lookups of the JDK that are known to matter.
    They missed 11 (see [Adversarial passes](docs/hazards.md#adversarial-passes)).
  - An adversarial pass by another model has to find nothing on the version that has those fixes.
  When both are met, stop requiring the option, and update the help, `doctor`, the MCP descriptions, the docs, and the specification's sentence about the core set.
- Needless refusals of common code, from the adversarial pass:
  - A selection that only assigns a local declared before it without a value (`String s;`, then extract `s = f();`): `would-introduce-errors`, "variable s might not have been initialized".
  - Every refactoring in a project that uses Lombok: `annotation-processor` (documented).
  - Renaming an enum constant that has a body: `binding-would-change`.
  - A file with a Unicode escape in an identifier: every refactoring in it (`unicode-escape`).
  - Extract Method in an enum constant body, an interface default method or a field initializer: `unsupported-place` (documented), though Extract IIFE works there.
  - Move Static Member into a class whose name a local variable obscures at a call: `would-introduce-errors` instead of using the qualified name.
- Not covered by the adversarial pass:
  - `--commit`, the MCP server and `request` (tried only a little, with Rename), and the refactorings other than Rename, Extract Method, Extract IIFE and Move Static Member.
  - Spring and other real frameworks, annotation processors of others than Lombok, Kotlin or Groovy sources beside Java, and Gradle with generated sources.
  - `--release` 8, 11 and 17 projects, Windows, Javadoc under `-Xdoclint`, and real projects other than JSON-java.

- Rename limits found while choosing the performance projects (`perf/config.json`):
  - `would-rename-file`: a public top-level class cannot be renamed yet, so the performance projects rename a method.
- Forms that the docs or a refusal call not supported, by refactoring:
  - Rename: record components, and a static import that also imports members that keep their name (`static-import-shared`).
  - Move Static Member: interfaces and enums as targets.
  - Convert to Instance Method: generic methods, generic target classes, and a recursive call with another receiver than the parameter.
  - Make Method Static: the specification's `members` mode.
  - Extract Constant: into an enum, and occurrences in other files.
  - Extract Object from Arguments: other layouts than a new record, generic records, an existing type, and choosing where the record goes.
  - Inline Variable: fields, parameters, only some uses, and an initializer with effects that is used once.
  - Inline Function: `inlineAll` and `newLocalNames`.
  - Introduce Guard Clause: an `if` with an `else` or with statements after it, in a method that returns a value, in a `switch` case or `try`, and the opposite direction.
  - Replace Duplicate Method: methods of different classes, with other signatures or modifiers, or that can be overridden.
  - Replace Parameter with Value: constants as arguments, and parameters of constructors, lambdas and interface methods.
  - Everywhere: Unicode escapes outside literals and comments.
- [docs/hazards.md](docs/hazards.md) answers the hazards for Rename and Extract Method only; write the answers of the other refactorings down.
- Options of the specification that are not supported yet: `allowFewerEvaluations` for Extract Variable.
- Extract IIFE writes the full names of types, such as `java.lang.String`; the other refactorings write simple names, with an import where that captures nothing (`TypeNames`).
- MCP server and `explain-refusal`: `explain_refusal` gives no `example`.
- Decide whether these belong in the specification's limitations; the tool accepts them, some with the warning `string-matches-name`:
  a name compared with `Method.getName()`, as in a `Proxy` handler or a `switch`; a constant of a non-Java file that names a member alone, or that code matches with a listing (`getFields`, `Introspector`); the names `Main$1`, `Main$2` of anonymous classes, which Extract Method can swap; and code that walks the stack to find its class.
- `class-dependent-code` refuses every `Method.invoke`, `Field.get` and similar call in code that moves to another class.
  It could accept one whose object is known to be of a public member.
- Names in Kotlin, Groovy, Scala and Clojure sources are found as words, not bound: a use of an inherited member that does not name its class, or of `getTotal` as `total`, is missed.
- Workspaces that are built (see [the workspace](docs/command-line.md#the-workspace)):
  - Analyze parts that declare the same class, such as the two versions of one in a multi-release jar, or two programs that both use a third.
  - Find what makes an annotation processor's output depend on a change, instead of building again after every change of Java code.
  - Rename a type that a `module-info.java` names when the build compiles several parts: it is refused, because the program that a refactoring works on has no module declarations.
  - Accept an edit in a file where a type that the compiler infers differs between Java versions, such as that of `Arrays.asList(1, "a")`; now every edit in such a file is refused when the build compiles it for an older Java than other parts.
  - A module that its aggregator lists from a directory that is not around it (`<module>../app</module>`, `includeFlat`) is refused; build the aggregator instead, and check that nothing else of it uses the module.
  - Speed: a request compiles each part that it can matter to twice.
