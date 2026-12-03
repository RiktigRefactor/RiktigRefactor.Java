public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int area(int scale, Size size) {
        int width = size.width();
        int height = size.height();
        return scale * width * height;
    }

    record Size(int width, int height) {}

    public static void main(String[] args) {
        check(area(2, new Size(3, 4)) == 24, "area");
    }
}
