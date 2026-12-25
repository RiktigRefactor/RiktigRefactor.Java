public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int add(Point point) {
        @Deprecated int a = point.a();
        int b = point.b();
        return a + b;
    }

    record Point(@Deprecated int a, int b) {}

    public static void main(String[] args) {
        check(add(new Point(1, 2)) == 3, "add");
    }
}
