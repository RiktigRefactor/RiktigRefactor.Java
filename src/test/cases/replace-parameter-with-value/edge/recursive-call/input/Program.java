public class Program {
    static int sum(int n, int /*|*/step) {
        if (n <= 0) {
            return 0;
        }
        return n + sum(n - step, 1);
    }

    public static void main(String[] args) {
        if (sum(4, 1) != 10) {
            throw new AssertionError();
        }
    }
}
