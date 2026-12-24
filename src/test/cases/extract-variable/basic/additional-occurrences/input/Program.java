public class Program {
    static int area(int width, int height) {
        int doubled = /*[*/width * height/*]*/ + /*additionalOccurrences:[*/width * height/*additionalOccurrences:]*/;
        if (doubled > 0) {
            return /*additionalOccurrences:[*/width * height/*additionalOccurrences:]*/;
        }
        return doubled;
    }

    public static void main(String[] args) {
        check(area(2, 3) == 6);
        check(area(0, 3) == 0);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
