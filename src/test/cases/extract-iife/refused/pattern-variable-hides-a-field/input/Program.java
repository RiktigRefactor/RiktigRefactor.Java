public class Program {
    static String text = "field";

    static String kind(Object value) {
        if (/*[*/value instanceof String text/*]*/) {
            return text.length() == 1 ? "one" : "many";
        }
        return "other";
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
