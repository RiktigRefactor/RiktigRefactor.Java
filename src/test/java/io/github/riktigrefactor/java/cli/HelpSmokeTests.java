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
        var process = new ProcessBuilder(
                        javaExecutable, "-cp", System.getProperty("java.class.path"), Main.class.getName(), "--help")
                .redirectErrorStream(true)
                .start();

        String output = new String(process.getInputStream().readAllBytes()).replace("\r\n", "\n");
        int exitCode = process.waitFor();

        Approvals.verify("exit code: " + exitCode + "\n\n" + output);
    }
}
