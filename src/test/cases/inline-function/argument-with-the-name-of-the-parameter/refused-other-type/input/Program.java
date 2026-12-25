public class Program {
    static long half(long c) {
        return c * 1_000_000_000;
    }

    public static void main(String[] args) {
        int c = args.length + 3;
        long result = /*|*/half(c);
        if (result != 3_000_000_000L) {
            throw new AssertionError(result);
        }
    }
}
