# riktig-java

Behavior-preserving refactorings for Java, built for AI agents.
When it cannot prove that a change is safe, it refuses with a reason.
Every refactoring but Rename is still experimental, and for now Rename needs `--experimental` too.
The releases so far are all prereleases.

```shell
npm install --global riktig-java
riktig-java skill
```

Or run it without installing: `npx -y riktig-java skill`.

No JDK is needed: npm installs a Java runtime for Linux (glibc), macOS or Windows, on x64 or arm64.
Set `RIKTIG_JAVA` to the `java` program of a JDK 25 or later to run it on that one instead.
A workspace with a Maven or Gradle build needs what that build needs.

To use the MCP server, add this to your MCP client's configuration:

```json
{ "mcpServers": { "riktig-java": { "command": "npx", "args": ["-y", "riktig-java", "mcp"] } } }
```

See [the project](https://github.com/RiktigRefactor/RiktigRefactor.Java#readme) for the refactorings and their options.
