public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    interface Shape {
        int /*|*/area(int w, int h);
    }

    public static void main(String[] args) {
        Shape shape = (w, h) -> w * h;
        check(shape.area(2, 3) == 6, "area");
    }
}
