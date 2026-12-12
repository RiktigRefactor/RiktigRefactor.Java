# To do

## Remaining work

- Performance benchmark (`perf/`): add the 10k and 100k projects.
  Rename refuses a workspace when any file has a Unicode escape (`unicode-escape`), and when the code does not compile on the JDK alone (`input-has-errors`, for generated classes or libraries).
  commons-cli, commons-lang, gson, jsoup and commons-codec fail the first; commons-pool, commons-collections, HdrHistogram and commons-bcel the second.
  Either support Unicode escapes (see the Spec TODO) or find JDK-only projects without them, of about 10,000 and 100,000 lines.
- Make the tool standalone (see [principles](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/principles.md#standalone)): bundle a `jlink` runtime that includes `jdk.compiler`.
- Read the classpath from the repo's Maven or Gradle instead of refusing code that uses libraries.
- Refuse cleanly when the repo uses a language version the bundled analyzer cannot parse, and when the repo's build tool is missing but needed.
