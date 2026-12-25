public class Program {
    static class Target {
        static String text(
                int value) {
            if (value > 0) {

                return """
                one
              two
            """;
            }
            return "";
        }
    }

    public static void main(String[] args) {
        if (!(Program.Target.text(1).equals("    one\n  two\n"))) {
            throw new AssertionError();
        }
    }
}
