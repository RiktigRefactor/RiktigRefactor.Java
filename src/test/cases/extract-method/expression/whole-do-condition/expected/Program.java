public class Program {
    static String padded(String text) {
        do {
            text = text + "_";
        } while (holdsHere(text));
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
        check(padded("abcd").equals("abcd_"));
    }
}
