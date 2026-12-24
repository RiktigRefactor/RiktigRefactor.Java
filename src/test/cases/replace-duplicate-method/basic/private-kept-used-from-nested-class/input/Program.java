public class Program {
    private static int /*keep:|*/negate(int value) {
        return -value;
    }

    private static int /*|*/opposite(int value) {
        return -value;
    }

    static class Helper {
        int apply(int value) {
            return opposite(value);
        }
    }

    public static void main(String[] args) {
        if (new Helper().apply(3) != -3 || negate(2) != -2) {
            throw new AssertionError();
        }
    }
}
