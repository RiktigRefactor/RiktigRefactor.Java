# To do

## Remaining work

- Rename limits found while choosing the performance projects (`perf/config.json`):
  - `input-has-errors` for a workspace with several `module-info.java` files, because it is compiled as one module.
  - `would-rename-file`: a public top-level class cannot be renamed yet, so the performance projects rename a method.
  - `input-has-errors` for code that does not compile on JDK 25 alone: commons-collections 4 (`addLast` on a `List`), and anything that needs a library or generated sources (JCTools, HdrHistogram, commons-pool, commons-bcel, JUnit 4, Batik).
- Make the tool standalone (see [principles](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/correctness-and-refusal-principles.md#standalone)): bundle a `jlink` runtime that includes `jdk.compiler`.
- Read the classpath from the repo's Maven or Gradle instead of refusing code that uses libraries.
- Refuse cleanly when the repo uses a language version the bundled analyzer cannot parse, and when the repo's build tool is missing but needed.
- Decide on moving from JDK 25 to JDK 27: it raises the Java that users need, and Microsoft, whose build `.mise.toml` uses, ships no JDK 27.
- Options of the specification that are not supported yet: `allowFewerEvaluations` for Extract Variable.
- MCP server and `explain-refusal`: no `batch` tool until the tool has batch mode; `explain_refusal` gives no `example`.
- Move Static Member and Convert to Instance Method leave a comment above the moved member behind, where it seems to describe the next one.
- Decide whether refusing to rename or re-sign a member of a serializable class without `serialVersionUID` (`serial-version-would-change`) should be a documented limitation in the specification instead.
  It also refuses many changes to exception classes.
- Decide whether these belong in the specification's limitations; the tool accepts them, some with the warning `string-matches-name`:
  a name compared with `Method.getName()`, as in a `Proxy` handler or a `switch`; a constant of a non-Java file that names a member alone, or that code matches with a listing (`getFields`, `Introspector`); the names `Main$1`, `Main$2` of anonymous classes, which Extract Method can swap; and code that walks the stack to find its class.
- `class-dependent-code` refuses every `Method.invoke`, `Field.get` and similar call in code that moves to another class.
  It could accept one whose object is known to be of a public member.
- Names in Kotlin, Groovy, Scala and Clojure sources are found as words, not bound: a use of an inherited member that does not name its class, or of `getTotal` as `total`, is missed.
