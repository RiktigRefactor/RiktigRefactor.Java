package io.github.riktigrefactor.java.cli;

import java.io.IOException;
import java.nio.file.Path;
import org.approvaltests.Approvals;
import org.junit.jupiter.api.Test;

class HelpSmokeTests {
    @Test
    void canStartAndPrintHelp() throws IOException, InterruptedException {
        String javaExecutable =
                Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var builder = new ProcessBuilder(
                        javaExecutable, "-cp", System.getProperty("java.class.path"), Main.class.getName(), "--help")
                .redirectErrorStream(true);
        // A JVM that reads these says so in its output.
        builder.environment().remove("JAVA_TOOL_OPTIONS");
        builder.environment().remove("_JAVA_OPTIONS");
        var process = builder.start();

        String output = new String(process.getInputStream().readAllBytes()).replace("\r\n", "\n");
        int exitCode = process.waitFor();

        Approvals.verify("exit code: " + exitCode + "\n\n" + output);
    }
}
