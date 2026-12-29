public class Program {
    /*[*//**
     * Adds.
     *
     * @deprecated add yourself
     *//*]*/
    static int total(int count) {
        return count + 1;
    }

    static boolean isMarkedInTheClassFile() {
        String attribute = "Depre".concat("cated");
        try (var file = Program.class.getResourceAsStream("Program.class")) {
            byte[] bytes = file.readAllBytes();
            return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains(attribute);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    public static void main(String[] args) {
        if (!isMarkedInTheClassFile() || total(3) != 4) {
            throw new AssertionError();
        }
    }
}
