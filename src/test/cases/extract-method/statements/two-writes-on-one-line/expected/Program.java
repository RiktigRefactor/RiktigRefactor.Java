public class Program {
    public static void main(String[] args) {
        int a = 1;
        int b = 2;
        if (args.length == 0) { var mixResult = mix(a, b);
        a = mixResult.a();
        b = mixResult.b(); }
        if (a != 3 || b != 5) {
            throw new AssertionError(a + " " + b);
        }
    }

    private static MixResult mix(int a, int b) {
        a += b; b += a;
        return new MixResult(a, b);
    }

    private record MixResult(int a, int b) {}
}
