// Makes the npm packages of riktig-java: the tool itself, and one package per platform with its Java runtime.
//
// Usage: node npm/pack.js main <version> <jar> <output directory>
//        node npm/pack.js platform <version> <output directory>    for this platform, with the JDK in JAVA_HOME
"use strict";
const { execFileSync, execSync } = require("node:child_process");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");

const platforms = ["linux-x64", "linux-arm64", "darwin-x64", "darwin-arm64", "win32-x64", "win32-arm64"];
const root = path.join(__dirname, "..");
const common = {
    repository: { type: "git", url: "git+https://github.com/RiktigRefactor/RiktigRefactor.Java.git" },
    homepage: "https://github.com/RiktigRefactor/RiktigRefactor.Java#readme",
    publishConfig: { access: "public" },
};

function copy(from, to) {
    fs.mkdirSync(path.dirname(to), { recursive: true });
    fs.copyFileSync(from, to);
}

// npm leaves symbolic links out of a package, and jlink links the runtime's license files.
function replaceLinksWithCopies(directory) {
    for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        const file = path.join(directory, entry.name);
        if (entry.isDirectory()) replaceLinksWithCopies(file);
        if (!entry.isSymbolicLink()) continue;
        const target = fs.realpathSync(file);
        fs.rmSync(file);
        fs.copyFileSync(target, file);
    }
}

function pack(stage, manifest, output) {
    fs.writeFileSync(path.join(stage, "package.json"), `${JSON.stringify(manifest, null, 2)}\n`);
    fs.mkdirSync(output, { recursive: true });
    execSync(`npm pack --pack-destination "${path.resolve(output)}"`, { cwd: stage, stdio: "inherit" });
}

function packMain(stage, version, jar, output) {
    copy(path.join(root, "npm", "riktig-java.js"), path.join(stage, "bin", "riktig-java.js"));
    copy(path.join(root, "npm", "newer-version.js"), path.join(stage, "bin", "newer-version.js"));
    copy(path.join(root, "src", "main", "resources", "SKILL.md"), path.join(stage, "SKILL.md"));
    copy(path.join(root, "npm", "README.md"), path.join(stage, "README.md"));
    copy(path.join(root, "LICENSE"), path.join(stage, "LICENSE"));
    copy(jar, path.join(stage, "tool", "riktig-java.jar"));
    const manifest = {
        name: "riktig-java",
        version,
        description:
            "Behavior-preserving refactorings for Java, built for AI agents. Refuses when it cannot prove a change is safe.",
        license: "MIT",
        ...common,
        bin: { "riktig-java": "bin/riktig-java.js" },
        engines: { node: ">=22" },
        optionalDependencies: Object.fromEntries(platforms.map((name) => [`@riktigrefactor/java-${name}`, version])),
    };
    pack(stage, manifest, output);
}

function packPlatform(stage, version, output) {
    const platform = `${process.platform}-${process.arch}`;
    if (!platforms.includes(platform)) throw new Error(`no package is published for ${platform}`);
    if (!process.env.JAVA_HOME) throw new Error("set JAVA_HOME to the JDK to take the runtime from");
    const runtime = path.join(stage, "runtime");
    execFileSync(
        path.join(process.env.JAVA_HOME, "bin", "jlink"),
        [
            // Every module: the tool analyzes code against the modules of the Java that it runs on.
            "--add-modules", "ALL-MODULE-PATH",
            "--module-path", path.join(process.env.JAVA_HOME, "jmods"),
            "--strip-debug", "--no-man-pages", "--no-header-files", "--compress", "zip-9",
            "--output", runtime,
        ],
        { stdio: "inherit" },
    );
    replaceLinksWithCopies(runtime);
    const manifest = {
        name: `@riktigrefactor/java-${platform}`,
        version,
        description: `The Java runtime of riktig-java for ${platform}.`,
        license: "GPL-2.0-only WITH Classpath-exception-2.0",
        ...common,
        os: [process.platform],
        cpu: [process.arch],
    };
    if (process.platform === "linux") manifest.libc = ["glibc"];
    pack(stage, manifest, output);
}

const [kind, version, ...rest] = process.argv.slice(2);
const stage = fs.mkdtempSync(path.join(os.tmpdir(), "riktig-java-npm-"));
try {
    if (kind === "main" && rest.length === 2) packMain(stage, version, rest[0], rest[1]);
    else if (kind === "platform" && rest.length === 1) packPlatform(stage, version, rest[0]);
    else throw new Error("usage: node npm/pack.js main VERSION JAR OUTPUT | platform VERSION OUTPUT");
} finally {
    fs.rmSync(stage, { recursive: true, force: true });
}
