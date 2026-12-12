public class Program {
    public static void main(String[] args) {
        int a = 1;
        int b = 2;
        var mixResult2 = mix(a, b);
        a = mixResult2.a();
        b = mixResult2.b();
        int mixResult = a + b;
        if (mixResult != 8) {
            throw new AssertionError(mixResult);
        }
    }

    private static MixResult mix(int a, int b) {
        a += b;
        b += a;
        return new MixResult(a, b);
    }

    private record MixResult(int a, int b) {}
}
