import java.util.function.*;

public class Program {
    public static void main(String[] args) {
        int offset = 1;
        IntUnaryOperator scale = value -> scaled(value, offset);
        int result = scale.applyAsInt(3);
        if (result != 7) {
            throw new AssertionError(result);
        }
    }

    private static int scaled(int value, int offset) {
        return value * 2 + offset;
    }
}
