public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/countDown(int n, int total, int step) {
        if (n <= 0) {
            return total;
        }
        return countDown(n - step, total + n, step);
    }

    public static void main(String[] args) {
        check(countDown(4, 0, 1) == 10, "countDown");
    }
}
