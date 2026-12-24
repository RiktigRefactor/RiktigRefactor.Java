# To do

## Remaining work

- Rename limits found while choosing the performance projects (`perf/config.json`):
  - `would-rename-file`: a public top-level class cannot be renamed yet, so the performance projects rename a method.
- Make the tool standalone (see [principles](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/correctness-and-refusal-principles.md#standalone)): bundle a `jlink` runtime that includes `jdk.compiler`.
- Options of the specification that are not supported yet: `allowFewerEvaluations` for Extract Variable.
- MCP server and `explain-refusal`: no `batch` tool until the tool has batch mode; `explain_refusal` gives no `example`.
- Move Static Member and Convert to Instance Method leave a comment above the moved member behind, where it seems to describe the next one.
- Decide whether these belong in the specification's limitations; the tool accepts them, some with the warning `string-matches-name`:
  a name compared with `Method.getName()`, as in a `Proxy` handler or a `switch`; a constant of a non-Java file that names a member alone, or that code matches with a listing (`getFields`, `Introspector`); the names `Main$1`, `Main$2` of anonymous classes, which Extract Method can swap; and code that walks the stack to find its class.
- `class-dependent-code` refuses every `Method.invoke`, `Field.get` and similar call in code that moves to another class.
  It could accept one whose object is known to be of a public member.
- Names in Kotlin, Groovy, Scala and Clojure sources are found as words, not bound: a use of an inherited member that does not name its class, or of `getTotal` as `total`, is missed.
