public class Program {
    public static void main(String[] args) {
        int value = 2;
        int result = 0;
        result = twice(result, value);
        String label = "twice";
        if (result != 4 || label.length() != 5) {
            throw new AssertionError(result);
        }
    }

    private static int twice(int result, int value) {
        result = value * 2;
        return result;
    }
}
