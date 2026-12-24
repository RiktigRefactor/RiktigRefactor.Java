# To do

## Remaining work

- Rename limits found while choosing the performance projects (`perf/config.json`):
  - `unicode-escape`: a single `\uXXXX` anywhere in the workspace refuses every rename (commons-lang, commons-codec, gson, jsoup, picocli, jackson-core, xalan, tomcat, and most others).
  - A `module-info.java` in the workspace crashes the analysis with `IllegalArgumentException` (JavaFastPFOR, JGraphT, RoaringBitmap, jfreesvg, commons-jcs).
  - `would-rename-file`: a public top-level class cannot be renamed yet, so the performance projects rename a method.
  - `input-has-errors` for code that does not compile on JDK 25 alone: commons-collections 4 (`addLast` on a `List`), and anything that needs a library or generated sources (JCTools, HdrHistogram, commons-pool, commons-bcel, JUnit 4, Batik).
- Make the tool standalone (see [principles](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/correctness-and-refusal-principles.md#standalone)): bundle a `jlink` runtime that includes `jdk.compiler`.
- Read the classpath from the repo's Maven or Gradle instead of refusing code that uses libraries.
- Refuse cleanly when the repo uses a language version the bundled analyzer cannot parse, and when the repo's build tool is missing but needed.
- Extract IIFE writes type annotations into the lambda's parameter and return types without refusing them, as Extract Method does (`unknown-annotation`); an annotation processor could act on them there.
- Decide on moving from JDK 25 to JDK 27: it raises the Java that users need, and Microsoft, whose build `.mise.toml` uses, ships no JDK 27.
