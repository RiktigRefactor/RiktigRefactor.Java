public class Program {
    static int sum(int n) {
        int step = 1;
        if (n <= 0) {
            return 0;
        }
        return n + sum(n - step);
    }

    public static void main(String[] args) {
        if (sum(4) != 10) {
            throw new AssertionError();
        }
    }
}
