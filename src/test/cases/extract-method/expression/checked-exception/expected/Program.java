public class Program {
    static int parse(String text) throws Exception {
        if (text.isEmpty()) {
            throw new Exception("empty");
        }
        return text.length();
    }

    public static void main(String[] args) throws Exception {
        int length = extracted();
        if (length != 3) {
            throw new AssertionError(length);
        }
    }

    private static int extracted() throws Exception {
        return parse("abc");
    }
}
