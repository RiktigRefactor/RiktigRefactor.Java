public class Program {
    public static void main(String[] args) {
        int one = /*additionalOccurrences:[*//*[*/1/*]*//*additionalOccurrences:]*/;
        check(one == 1);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
