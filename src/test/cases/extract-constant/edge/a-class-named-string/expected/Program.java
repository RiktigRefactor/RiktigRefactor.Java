public class Program {
    static final java.lang.String GREETING = "hello";

    static class String {}

    public static void main(java.lang.String[] args) {
        if (!GREETING.startsWith("he") || new String().equals("hello")) {
            throw new AssertionError();
        }
    }
}
