package io.github.riktigrefactor.java.cli;

/** Instructions that let an AI agent install a stub skill, its own way, that sends it to {@code riktig-java skill}. */
final class InstallInstructions {
    private InstallInstructions() {}

    static String from(String skill) {
        String[] lines = skill.replace("\r\n", "\n").split("\n");
        int frontMatterEnd = 1;
        while (!"---".equals(lines[frontMatterEnd])) {
            frontMatterEnd++;
        }
        String frontMatter = String.join("\n", java.util.Arrays.copyOfRange(lines, 0, frontMatterEnd + 1));
        return """
                # Install the riktig-java skill

                1. Ask the user: install it for this directory only, or globally?
                1. Install a skill named `riktig-java`, the way you (the AI agent) do it.
                   Use everything below the line as its contents.

                ---

                %s

                Run `riktig-java skill` and follow what it prints.
                """.formatted(frontMatter);
    }
}
