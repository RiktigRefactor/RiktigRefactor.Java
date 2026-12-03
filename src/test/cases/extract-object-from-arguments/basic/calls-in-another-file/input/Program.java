public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/dist(int x, int y) {
        return x * x + y * y;
    }

    public static void main(String[] args) {
        check(dist(3, 4) == 25, "dist");
        check(Helper.run() == 25, "helper");
    }
}
