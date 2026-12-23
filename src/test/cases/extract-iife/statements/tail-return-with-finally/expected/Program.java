public class Program {
    static int last = 0;

    static int f(int x) {
        int n = x;
        return ((java.util.function.IntBinaryOperator) (xArg, nArg) -> { try {
            if (xArg > 0) {
                return nArg;
            }
            nArg = 7;
            return nArg;
        } finally {
            nArg = 99;
            last = nArg;
        } }).applyAsInt(x, n);
    }

    public static void main(String[] args) throws Exception {
        if (f(1) != 1 || last != 99 || f(0) != 7) {
            throw new AssertionError();
        }
    }
}
