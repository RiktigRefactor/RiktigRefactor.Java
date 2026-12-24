public class Program {
    public static void main(String[] args) {
        long whole = /*[*/1/*]*/;
        long other = /*additionalOccurrences:[*/1L/*additionalOccurrences:]*/;
        check(whole == other);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
