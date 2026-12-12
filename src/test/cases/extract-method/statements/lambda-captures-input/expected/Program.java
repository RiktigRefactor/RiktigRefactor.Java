import java.util.function.*;

public class Program {
    public static void main(String[] args) {
        int base = 3;
        int result = 0;
        result = check(base, result);
        if (result != 7) {
            throw new AssertionError(result);
        }
    }

    private static int check(int base, int result) {
        IntUnaryOperator add = value -> value + base;
        result = add.applyAsInt(4);
        return result;
    }
}
