public class Program {
    public static void main(String[] args) {
        int count = 1;
        if (args.length == 0) {
            /*[*/String text = """
                hello
                  world
                """;
            if (!text.equals("hello\n  world\n")) {
                throw new AssertionError(text);
            }
            count++;/*]*/
        }
        if (count != 2) {
            throw new AssertionError(count);
        }
    }
}
