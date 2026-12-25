public class Program {
    static String kind(String text) {
        if (!(/*[*/text.isEmpty()/*]*/)) {
            return "some";
        }
        return "none";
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
