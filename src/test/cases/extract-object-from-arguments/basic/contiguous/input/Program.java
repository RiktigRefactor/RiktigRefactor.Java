public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/area(int scale, int width, int height) {
        return scale * width * height;
    }

    public static void main(String[] args) {
        check(area(2, 3, 4) == 24, "area");
    }
}
