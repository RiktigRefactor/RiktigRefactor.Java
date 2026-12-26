// Installs the packed riktig-java with npm, as a user would, and runs it.
//
// Usage: node npm/test-package.js <directory holding the .tgz of riktig-java and of this platform's package>
"use strict";
const assert = require("node:assert");
const { spawnSync } = require("node:child_process");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { newerVersion } = require("./newer-version.js");

const root = path.join(__dirname, "..");
const packed = path.resolve(process.argv[2]);
const tarballs = fs.readdirSync(packed).filter((name) => name.endsWith(".tgz"));
const mainTarball = path.join(packed, tarballs.find((name) => /^riktig-java-\d/.test(name)));
const platformPrefix = `riktigrefactor-java-${process.platform}-${process.arch}-`;
const platformTarball = path.join(packed, tarballs.find((name) => name.startsWith(platformPrefix)));
const version = path.basename(mainTarball, ".tgz").slice("riktig-java-".length);
const scratch = fs.mkdtempSync(path.join(os.tmpdir(), "riktig-java-test-"));

// Nothing may lead the tool to a Java of this machine.
const environment = { ...process.env, npm_config_cache: path.join(scratch, "cache") };
delete environment.JAVA_HOME;
delete environment.RIKTIG_JAVA;

// Through a shell, because npm and the commands it installs are .cmd files on Windows.
function run(words, options = {}) {
    // Not "npm" in quotes: npm.cmd, found on the PATH by a quoted name, looks for npm in the current directory.
    const command = words.map((word) => (word === "npm" ? word : `"${word}"`)).join(" ");
    const result = spawnSync(command, { shell: true, encoding: "utf8", env: environment, ...options });
    process.stdout.write(`$ ${command}\n  exit ${result.status}\n`);
    return result;
}

function output(words, options) {
    const result = run(words, options);
    assert.strictEqual(result.status, 0, result.stdout + result.stderr);
    return result.stdout;
}

function install(name, tarballsToInstall, ...flags) {
    const prefix = path.join(scratch, name);
    output(["npm", "install", "--global", "--prefix", prefix, "--no-audit", "--no-fund", ...flags, ...tarballsToInstall]);
    return process.platform === "win32" ? path.join(prefix, "riktig-java.cmd") : path.join(prefix, "bin", "riktig-java");
}

const tool = install("installed", [mainTarball, platformTarball]);
const skill = fs.readFileSync(path.join(root, "src", "main", "resources", "SKILL.md"), "utf8");
assert.strictEqual(output([tool, "skill"]), skill);
assert.match(output([tool, "--help"]), /riktig-java rename/);
assert.ok(output([tool, "report-issue"]).includes(version), "report-issue names the packaged version");

const workspace = path.join(scratch, "workspace");
fs.mkdirSync(workspace);
const source = path.join(workspace, "Main.java");
fs.writeFileSync(source, "public class Main {\n    public static void main(String[] args) {\n        int totl = 1;\n    }\n}\n");
output([tool, "rename", "--experimental", "--workspace", workspace, "--file", "Main.java", "--at", "3:13", "--new-name", "total", "--apply"]);
assert.match(fs.readFileSync(source, "utf8"), /int total = 1;/);

const initialize = {
    jsonrpc: "2.0",
    id: 1,
    method: "initialize",
    params: { protocolVersion: "2025-11-25", capabilities: {}, clientInfo: { name: "test", version: "1" } },
};
const listTools = { jsonrpc: "2.0", id: 2, method: "tools/list" };
const answers = output([tool, "mcp"], { input: `${JSON.stringify(initialize)}\n${JSON.stringify(listTools)}\n` });
assert.match(answers, /"extract_method"/);

const npx = ["npm", "exec", "--yes", `--package=${mainTarball}`, `--package=${platformTarball}`, "--", "riktig-java", "skill"];
assert.strictEqual(output(npx, { cwd: scratch }), skill);

const withoutRuntime = install("without-runtime", [mainTarball], "--omit=optional");
assert.strictEqual(output([withoutRuntime, "skill"]), skill);
const refused = run([withoutRuntime, "--help"]);
assert.strictEqual(refused.status, 2);
assert.match(refused.stderr, /riktig-java needs Java, and this installation has none/);
const wrongJava = run([tool, "--help"], { env: { ...environment, RIKTIG_JAVA: "no-such-java" } });
assert.strictEqual(wrongJava.status, 2);
assert.match(wrongJava.stderr, /RIKTIG_JAVA \(no-such-java\) is not a Java 25 or later/);

assert.deepStrictEqual(newerVersion("1.0.0-ci.2", { latest: "0.9.0", next: "1.0.0-ci.10" }), { tag: "next", version: "1.0.0-ci.10" });
assert.strictEqual(newerVersion("1.0.0", { latest: "1.0.0", next: "1.0.1-ci.3" }), undefined);

fs.rmSync(scratch, { recursive: true, force: true });
console.log("The npm package installs and runs.");
