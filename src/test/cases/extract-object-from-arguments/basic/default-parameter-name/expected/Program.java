public class Program {
    static int area(BoxSize boxSize) {
        int width = boxSize.width();
        int height = boxSize.height();
        return width * height;
    }

    record BoxSize(int width, int height) {}

    public static void main(String[] args) {
        check(area(new BoxSize(2, 3)) == 6);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
