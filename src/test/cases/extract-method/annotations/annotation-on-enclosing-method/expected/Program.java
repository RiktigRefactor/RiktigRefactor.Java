public class Program {
    @interface Traced {}

    @Traced
    static int doubled(int value) {
        return twice(value);
    }

    private static int twice(int value) {
        return value * 2;
    }

    public static void main(String[] args) {
        int result = doubled(2);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
