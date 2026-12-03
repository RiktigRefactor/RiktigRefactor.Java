public class Program {
    private static int negate(int value) {
        return -value;
    }

    static class Helper {
        int apply(int value) {
            return negate(value);
        }
    }

    public static void main(String[] args) {
        if (new Helper().apply(3) != -3 || negate(2) != -2) {
            throw new AssertionError();
        }
    }
}
