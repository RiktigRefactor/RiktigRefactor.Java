# To do

## Remaining work

- Make the tool standalone (see [principles](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/principles.md#standalone)): bundle a `jlink` runtime that includes `jdk.compiler`.
- Read the classpath from the repo's Maven or Gradle instead of refusing code that uses libraries.
- Refuse cleanly when the repo uses a language version the bundled analyzer cannot parse, and when the repo's build tool is missing but needed.
