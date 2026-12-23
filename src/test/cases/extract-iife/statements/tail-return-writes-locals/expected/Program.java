public class Program {
    static int f(int x) {
        int n = 0;
        int k = 1;
        interface Extracted { int apply(int nArg, int xArg, int kArg); }
        return ((Extracted) (nArg, xArg, kArg) -> { nArg += xArg;
        kArg++;
        if (nArg > 3) {
            return nArg;
        }
        return nArg + kArg; }).apply(n, x, k);
    }

    public static void main(String[] args) throws Exception {
        if (f(1) != 3 || f(9) != 9) {
            throw new AssertionError();
        }
    }
}
