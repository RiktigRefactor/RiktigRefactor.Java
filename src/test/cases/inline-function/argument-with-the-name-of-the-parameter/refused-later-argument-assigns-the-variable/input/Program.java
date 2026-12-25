public class Program {
    static int sum(int c, int other) {
        return c * 10 + other;
    }

    public static void main(String[] args) {
        int c = args.length + 3;
        int result = /*|*/sum(c, ++c);
        if (result != 34) {
            throw new AssertionError(result);
        }
    }
}
