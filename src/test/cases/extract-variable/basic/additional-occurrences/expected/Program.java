public class Program {
    static int area(int width, int height) {
        int size = width * height;
        int doubled = size + size;
        if (doubled > 0) {
            return size;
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
