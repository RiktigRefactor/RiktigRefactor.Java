import java.util.function.*;

public class Program {
    static IntUnaryOperator doubler = value -> /*[*/value * 2/*]*/;

    public static void main(String[] args) {
        int result = doubler.applyAsInt(2);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
