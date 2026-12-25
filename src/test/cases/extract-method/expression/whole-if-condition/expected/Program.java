public class Program {
    static String kind(String text) {
        if (holdsHere(text)) {
            return "one";
        }
        return "many";
    }

    private static boolean holdsHere(String text) {
        return text.length() == 1;
    }

    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        check(kind("a").equals("one"));
        check(kind("ab").equals("many"));
    }
}
