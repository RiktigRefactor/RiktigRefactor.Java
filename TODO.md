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
- Options of the specification that are not supported yet: `--also` / `additionalOccurrences` for Extract Constant and Extract Variable.
- MCP server and `explain-refusal`: no `batch` tool until the tool has batch mode; `explain_refusal` gives no `example`.
- `extract-object-from-arguments` requires `parameterName`, which the specification makes optional.
- A `.java` file in the workspace that is a symbolic link to a file outside it is read, and written through.
- Move Static Member and Convert to Instance Method leave a comment above the moved member behind, where it seems to describe the next one.
- Decide whether refusing to rename or re-sign a member of a serializable class without `serialVersionUID` (`serial-version-would-change`) should be a documented limitation in the specification instead.
  It also refuses many changes to exception classes.
