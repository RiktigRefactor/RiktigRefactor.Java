public class Program {
    public static void main(String[] args) {
        int count = 4;
        int result = larger(count);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }

    private static int larger(int count) {
        return Math.max(count, 2);
    }
}
