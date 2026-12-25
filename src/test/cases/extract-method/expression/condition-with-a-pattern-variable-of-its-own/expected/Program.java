public class Program {
    static String kind(Object value) {
        if (holdsHere(value)) {
            return "one";
        }
        return "other";
    }

    private static boolean holdsHere(Object value) {
        return value instanceof String text && text.length() == 1;
    }

    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        check(kind("a").equals("one"));
        check(kind(1).equals("other"));
    }
}
