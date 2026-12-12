public class Program {
    static int factor = 2;

    int scaled(int value) {
        return scale(value);
    }

    private static int scale(int value) {
        return value * factor;
    }

    public static void main(String[] args) {
        int result = new Program().scaled(3);
        if (result != 6) {
            throw new AssertionError(result);
        }
    }
}
