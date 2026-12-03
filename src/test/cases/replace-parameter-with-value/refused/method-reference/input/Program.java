public class Program {
    static int twice(int /*|*/n) {
        return n * 2;
    }

    public static void main(String[] args) {
        java.util.function.IntUnaryOperator operator = Program::twice;
        if (twice(4) != 8 || operator.applyAsInt(4) != 8) {
            throw new AssertionError();
        }
    }
}
