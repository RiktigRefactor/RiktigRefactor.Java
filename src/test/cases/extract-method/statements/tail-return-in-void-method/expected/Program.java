public class Program {
    static int printed = 0;

    static void f(int x) {
        extracted(x);
    }

    private static void extracted(int x) {
        if (x > 0) {
            return;
        }
        printed++;
    }

    public static void main(String[] args) throws Exception {
        f(1);
        f(-1);
        if (printed != 1) {
            throw new AssertionError();
        }
    }
}
