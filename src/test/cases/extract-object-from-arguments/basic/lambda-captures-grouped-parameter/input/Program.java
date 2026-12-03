import java.util.function.IntSupplier;

public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/sumLater(int a, int b) {
        IntSupplier supplier = () -> a + b;
        return supplier.getAsInt();
    }

    public static void main(String[] args) {
        check(sumLater(3, 4) == 7, "sum");
    }
}
