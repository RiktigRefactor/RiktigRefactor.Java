public class Program {
    static Object f(int x) {
        return ((java.util.function.IntFunction<java.lang.Object>) (xArg) -> { if (xArg > 0) {
            return xArg > 5 ? 1 : 2;
        }
        return 'a'; }).apply(x);
    }

    public static void main(String[] args) throws Exception {
        if (!f(0).equals('a') || !f(1).equals(2)) {
            throw new AssertionError();
        }
    }
}
