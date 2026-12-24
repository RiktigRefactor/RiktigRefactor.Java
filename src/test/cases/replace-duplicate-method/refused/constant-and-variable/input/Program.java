public class Program {
    private static boolean /*|*/interned() {
        final String a = "a";
        return (a + "b") == "ab";
    }

    private static boolean /*keep:|*/built() {
        String a = "a";
        return (a + "b") == "ab";
    }

    public static void main(String[] args) {
        if (!interned() || built()) {
            throw new AssertionError();
        }
    }
}
