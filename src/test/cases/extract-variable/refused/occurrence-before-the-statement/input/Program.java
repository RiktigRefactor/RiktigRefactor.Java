public class Program {
    static int sum(int count) {
        int first = /*additionalOccurrences:[*/count + 1/*additionalOccurrences:]*/;
        int second = /*[*/count + 1/*]*/;
        return first + second;
    }

    public static void main(String[] args) {
        check(sum(1) == 4);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
