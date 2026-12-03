public class Program {
    static int shift(int value, int /*|*/offset) {
        return value + offset;
    }

    public static void main(String[] args) {
        if (shift(10, -3) != 7 || shift(1, -3) != -2) {
            throw new AssertionError();
        }
    }
}
