public class Program {
    int base = 10;

    class Inner {
        int value() {
            return base + 1;
        }
    }

    int compute() {
        return innerValue();
    }

    private int innerValue() {
        return new Inner().value();
    }

    public static void main(String[] args) {
        int result = new Program().compute();
        if (result != 11) {
            throw new AssertionError(result);
        }
    }
}
