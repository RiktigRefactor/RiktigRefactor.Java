# MCP server

`riktig-java mcp` runs a [Model Context Protocol](https://modelcontextprotocol.io/) server on stdin and stdout, so an AI agent can refactor with the same checks as on the [command line](command-line.md).
It serves clients of protocol version 2026-07-28, and of 2025-11-25.

## Setting it up

Download the jar from the [releases page](https://github.com/RiktigRefactor/RiktigRefactor.Java/releases), and give your MCP client this server, with the path of the jar:

```json
{
  "mcpServers": {
    "riktig-java": {
      "command": "npx",
      "args": ["-y", "riktig-java", "mcp"]
    }
  }
}
```

In Claude Code:

```shell
claude mcp add riktig-java -- npx -y riktig-java mcp
```

Until `riktig-java` is [on npm](../README.md#install), use `java` as the command, with `-jar /path/to/riktigrefactor-java-VERSION.jar mcp`; `java` must be Java 25.

## Tools

There is one tool for each refactoring, such as `rename` and `extract_method`, and `explain_refusal` and `list_refactorings`.
A call previews the edits, and writes them with `apply: true`.
A successful call always has a suggested commit message in `commit`.
Its prefix is `! r` when the result relied on an `allow…` option or has a warning that something may break, such as `framework-may-use`, and `. r` otherwise.
With `visible-outside-workspace` as the only such warning it stays `. r`, and the body has a line that names it.
`change_comment` and `remove_comment` have `c` instead of `r`, and with `tool-may-read-comment` the body has a line that names it.
Every refactoring is experimental, so each call needs `"experimental": true` in `options`.
Every location needs a `selectionPattern`.

Opening a workspace runs its Maven or Gradle build, also for a preview.
A build runs code that the project and its plugins choose, with your permissions, so use the tool only on code that you would build.
The build's output goes to a file and it gets no input, so it does not disturb the protocol; the first call on a workspace takes as long as its build, for which the server waits up to 20 minutes (see [the workspace](command-line.md#the-workspace)).
Calls are carried out one at a time, so others wait for the build; the server answers requests such as `ping` and `tools/list` meanwhile.
Some clients give up on a call sooner than that; when the build has ended, the same call answers fast.

```json
{
  "workspace": "/home/ana/shop",
  "location": { "file": "src/main/java/shop/Order.java", "selectionPattern": "int (total) =" },
  "options": { "newName": "sum", "experimental": true }
}
```
