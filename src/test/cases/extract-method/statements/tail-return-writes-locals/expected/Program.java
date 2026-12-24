public class Program {
    static int f(int x) {
        int n = 0;
        int k = 1;
        return extracted(n, x, k);
    }

    private static int extracted(int n, int x, int k) {
        n += x;
        k++;
        if (n > 3) {
            return n;
        }
        return n + k;
    }

    public static void main(String[] args) throws Exception {
        if (f(1) != 3 || f(9) != 9) {
            throw new AssertionError();
        }
    }
}
