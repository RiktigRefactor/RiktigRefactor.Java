import java.util.function.IntSupplier;

public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int sumLater(Point point) {
        int a = point.a();
        int b = point.b();
        IntSupplier supplier = () -> a + b;
        return supplier.getAsInt();
    }

    record Point(int a, int b) {}

    public static void main(String[] args) {
        check(sumLater(new Point(3, 4)) == 7, "sum");
    }
}
