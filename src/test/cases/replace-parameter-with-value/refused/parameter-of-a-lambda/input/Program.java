import java.util.function.IntUnaryOperator;

public class Program {
    public static void main(String[] args) {
        IntUnaryOperator twice = /*|*/n -> n * 2;
        if (twice.applyAsInt(2) != 4) {
            throw new AssertionError();
        }
    }
}
