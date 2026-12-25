public class Program {
    static int sum(int c, int other) {
        int twice = c * 2;
        return twice + other;
    }

    public static void main(String[] args) {
        int c = args.length + 3;
        int result = /*|*/sum(c, c + 1);
        if (result != 10) {
            throw new AssertionError(result);
        }
    }
}
