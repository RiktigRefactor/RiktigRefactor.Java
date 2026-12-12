import java.util.function.*;

public class Program {
    public static void main(String[] args) {
        int base = 3;
        int result = 0;
        /*[*/IntUnaryOperator add = value -> value + base;
        result = add.applyAsInt(4);/*]*/
        if (result != 7) {
            throw new AssertionError(result);
        }
    }
}
