public class Program {
    enum Operation {
        ADD {
            @Override
            int apply(int a, int b) {
                return a + b;
            }
        },
        SUBTRACT {
            @Override
            int apply(int a, int b) {
                return a - b;
            }
        };

        abstract int apply(int a, int b);
    }

    public static void main(String[] args) {
        if (Operation.SUBTRACT.apply(3, 1) != 2 || Operation.ADD.apply(3, 1) != 4) {
            throw new AssertionError();
        }
    }
}
