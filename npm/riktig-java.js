#!/usr/bin/env node
// Runs riktig-java on the Java runtime of the platform package that npm installs beside this one.
"use strict";
const { spawn, spawnSync } = require("node:child_process");
const fs = require("node:fs");
const path = require("node:path");
const { startCheckingForNewerVersion } = require("./newer-version.js");
const { version } = require("../package.json");

const packageDirectory = path.join(__dirname, "..");
const toolJar = path.join(packageDirectory, "tool", "riktig-java.jar");
const platformPackage = `@riktigrefactor/java-${process.platform}-${process.arch}`;
const javaProgramName = process.platform === "win32" ? "java.exe" : "java";
const minimumJavaMajorVersion = 25;
const exitError = 2;

function bundledJava() {
    try {
        const packageJson = require.resolve(`${platformPackage}/package.json`);
        return path.join(path.dirname(packageJson), "runtime", "bin", javaProgramName);
    } catch {
        return undefined;
    }
}

function isNewEnough(java) {
    const result = spawnSync(java, ["-version"], { encoding: "utf8" });
    const match = /version "(\d+)/.exec(result.stderr || "");
    return result.status === 0 && match !== null && Number(match[1]) >= minimumJavaMajorVersion;
}

function explainMissingJava(reason) {
    process.stderr.write(
        `riktig-java needs Java, and ${reason}\n` +
            `It brings its own in the npm package ${platformPackage}: reinstall without --omit=optional,\n` +
            `or set RIKTIG_JAVA to the java program of a JDK ${minimumJavaMajorVersion} or later.\n`,
    );
    return exitError;
}

function runTool(java, toolArguments) {
    return new Promise((resolve) => {
        const child = spawn(java, ["-jar", toolJar, ...toolArguments], { stdio: "inherit" });
        // An MCP client that stops the server signals this process, not the one that does the work.
        for (const signal of ["SIGINT", "SIGTERM", "SIGHUP"]) process.on(signal, () => child.kill(signal));
        child.on("error", (error) => resolve({ error }));
        child.on("close", (status) => resolve({ status }));
    });
}

async function main(argumentsForTool) {
    if (argumentsForTool[0] === "skill") {
        process.stdout.write(fs.readFileSync(path.join(packageDirectory, "SKILL.md"), "utf8"));
        return 0;
    }
    const override = process.env.RIKTIG_JAVA;
    if (override && !isNewEnough(override)) {
        return explainMissingJava(`RIKTIG_JAVA (${override}) is not a Java ${minimumJavaMajorVersion} or later.`);
    }
    const java = override || bundledJava();
    if (!java) return explainMissingJava("this installation has none.");
    const tellAboutNewerVersion = startCheckingForNewerVersion("riktig-java", version);
    const result = await runTool(java, argumentsForTool);
    tellAboutNewerVersion();
    if (result.error) return explainMissingJava(`${java} could not be run: ${result.error.message}`);
    if (result.status === null) return exitError;
    return result.status;
}

main(process.argv.slice(2)).then((exitCode) => {
    process.exitCode = exitCode;
});
