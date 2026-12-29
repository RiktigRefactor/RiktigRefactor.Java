public class Program {
    static int total(int count) {
        String text = """
                /*[*/// x/*]*/
                """;
        return text.length() == 5 ? count + 1 : 0;
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
