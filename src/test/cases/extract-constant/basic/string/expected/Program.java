public class Program {
    static final String GREETING = "hello";

    public static void main(String[] args) {
        String text = GREETING;
        if (!text.equals("hello")) {
            throw new AssertionError(text);
        }
    }
}
