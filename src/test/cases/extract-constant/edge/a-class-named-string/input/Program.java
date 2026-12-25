public class Program {
    static class String {}

    public static void main(java.lang.String[] args) {
        if (!/*[*/"hello"/*]*/.startsWith("he") || new String().equals("hello")) {
            throw new AssertionError();
        }
    }
}
