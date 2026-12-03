import java.util.function.IntBinaryOperator;

public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/add(int a, int b) {
        return a + b;
    }

    public static void main(String[] args) {
        IntBinaryOperator op = Program::add;
        check(op.applyAsInt(1, 2) == 3, "add");
    }
}
