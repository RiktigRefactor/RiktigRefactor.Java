public class Program {
    static String kind(String text) {
        if (/*[*/text.length() == 1/*]*/) {
            return "one";
        }
        return "many";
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
