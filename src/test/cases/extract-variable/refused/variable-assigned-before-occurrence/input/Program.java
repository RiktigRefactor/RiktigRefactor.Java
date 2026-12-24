public class Program {
    static int twice(int count) {
        int first = /*[*/count + 1/*]*/;
        count = 10;
        int second = /*additionalOccurrences:[*/count + 1/*additionalOccurrences:]*/;
        return first * 100 + second;
    }

    public static void main(String[] args) {
        check(twice(1) == 211);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
