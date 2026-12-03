public class Program {
    static String out = "";

    static void run(boolean flag) {
        /*|*/if (flag) {
            out = """
                hi
                """;
        }
    }

    public static void main(String[] args) {
        run(true);
    }
}
