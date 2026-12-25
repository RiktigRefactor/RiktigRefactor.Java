public class Program {
    static String kind(Object value) {
        if (((java.util.function.Predicate<java.lang.Object>) (valueArg) -> valueArg instanceof String text && text.length() == 1).test(value)) {
            return "one";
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
