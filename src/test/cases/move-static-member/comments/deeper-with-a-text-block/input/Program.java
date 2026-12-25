public class Program {
    static String /*|*/text(
            int value) {
        if (value > 0) {

            return """
                one
              two
            """;
        }
        return "";
    }

    static class Target {}

    public static void main(String[] args) {
        if (!(text(1).equals("    one\n  two\n"))) {
            throw new AssertionError();
        }
    }
}
