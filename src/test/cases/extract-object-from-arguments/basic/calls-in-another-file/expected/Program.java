public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int dist(Point point) {
        int x = point.x();
        int y = point.y();
        return x * x + y * y;
    }

    record Point(int x, int y) {}

    public static void main(String[] args) {
        check(dist(new Point(3, 4)) == 25, "dist");
        check(Helper.run() == 25, "helper");
    }
}
