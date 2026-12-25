public class Program {
    static String kind(String text) {
        if (!(holdsHere(text))) {
            return "some";
        }
        return "none";
    }

    private static boolean holdsHere(String text) {
        return text.isEmpty();
    }

    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        check(kind("").equals("none"));
        check(kind("ab").equals("some"));
    }
}
