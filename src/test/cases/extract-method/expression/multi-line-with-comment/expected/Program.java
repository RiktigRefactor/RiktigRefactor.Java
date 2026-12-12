public class Program {
    public static void main(String[] args) {
        int first = 1;
        int second = 2;
        int result = sum(first, second);
        if (result != 5) {
            throw new AssertionError(result);
        }
    }

    private static int sum(int first, int second) {
        return first // the base
                + second * 2;
    }
}
