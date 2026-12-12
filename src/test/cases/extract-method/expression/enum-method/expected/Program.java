public class Program {
    enum Operation {
        ADD,
        MULTIPLY;

        int apply(int left, int right) {
            return compute(left, right);
        }

        private int compute(int left, int right) {
            return this == ADD ? left + right : left * right;
        }
    }

    public static void main(String[] args) {
        int result = Operation.MULTIPLY.apply(2, 3) + Operation.ADD.apply(2, 3);
        if (result != 11) {
            throw new AssertionError(result);
        }
    }
}
