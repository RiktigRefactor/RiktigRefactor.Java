public class Program {
    static int doubled(int value) {
        int result = 0;
        result = twice(result, value);
        return result;
    } // end of doubled

    private static int twice(int result, int value) {
        result = value * 2;
        return result;
    }

    public static void main(String[] args) {
        int result = doubled(2);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
