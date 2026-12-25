public class Program {
    static String padded(String text) {
        while (holdsHere(text)) {
            text = text + "_";
        }
        return text;
    }

    private static boolean holdsHere(String text) {
        return text.length() < 3;
    }

    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        check(padded("a").equals("a__"));
        check(padded("abcd").equals("abcd"));
    }
}
