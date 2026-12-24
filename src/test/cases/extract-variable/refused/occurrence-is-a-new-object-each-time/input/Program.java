public class Program {
    static boolean same(StringBuilder text) {
        Object first = /*[*/text.toString()/*]*/;
        Object second = /*additionalOccurrences:[*/text.toString()/*additionalOccurrences:]*/;
        return first == second;
    }

    public static void main(String[] args) {
        check(!same(new StringBuilder("a")));
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
