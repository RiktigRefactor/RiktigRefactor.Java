public class Program {
    static int sum(int c, int other) {
        int twice = c * 2;
        return twice + other;
    }

    public static void main(String[] args) {
        int c = args.length + 3;
        int other = c + 1;
        int twice = c * 2;
        int result = twice + other;
        if (result != 10) {
            throw new AssertionError(result);
        }
    }
}
