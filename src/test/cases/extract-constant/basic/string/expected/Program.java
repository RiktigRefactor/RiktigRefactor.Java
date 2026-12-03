public class Program {
    static final java.lang.String GREETING = "hello";

    public static void main(String[] args) {
        String text = GREETING;
        if (!text.equals("hello")) {
            throw new AssertionError(text);
        }
    }
}
