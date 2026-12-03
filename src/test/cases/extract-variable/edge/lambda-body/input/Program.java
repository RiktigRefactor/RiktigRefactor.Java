import java.util.function.IntUnaryOperator;

public class Program {
    public static void main(String[] args) {
        IntUnaryOperator twice = x -> /*[*/x * 2/*]*/;
        if (twice.applyAsInt(4) != 8) {
            throw new AssertionError();
        }
    }
}
