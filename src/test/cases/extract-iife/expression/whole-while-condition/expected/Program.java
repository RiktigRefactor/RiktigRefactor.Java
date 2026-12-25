public class Program {
    static String padded(String text) {
        while (((java.util.function.Predicate<java.lang.String>) (textArg) -> textArg.length() < 3).test(text)) {
            text = text + "_";
        }
        return text;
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
