public class Program {
    static int /*|*/area(int width, int height) {
        return width * height;
    }

    public static void main(String[] args) {
        check(area(2, 3) == 6);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
