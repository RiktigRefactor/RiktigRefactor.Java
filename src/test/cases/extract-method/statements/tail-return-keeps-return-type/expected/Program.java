public class Program {
    static Object f(int x) {
        return extracted(x);
    }

    private static Object extracted(int x) {
        if (x > 0) {
            return x > 5 ? 1 : 2;
        }
        return 'a';
    }

    public static void main(String[] args) throws Exception {
        if (!f(0).equals('a') || !f(1).equals(2)) {
            throw new AssertionError();
        }
    }
}
