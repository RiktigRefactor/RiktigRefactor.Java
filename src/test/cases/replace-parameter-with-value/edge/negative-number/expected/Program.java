public class Program {
    static int shift(int value) {
        int offset = -3;
        return value + offset;
    }

    public static void main(String[] args) {
        if (shift(10) != 7 || shift(1) != -2) {
            throw new AssertionError();
        }
    }
}
