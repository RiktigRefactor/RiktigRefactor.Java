public class Program {
    enum Operation {
        ADD {
            @Override
            int apply(int left, int right) {
                return /*[*/left + right/*]*/;
            }
        };

        abstract int apply(int left, int right);
    }

    public static void main(String[] args) {
        int result = Operation.ADD.apply(1, 2);
        if (result != 3) {
            throw new AssertionError(result);
        }
    }
}
