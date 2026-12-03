public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/sum(int base, int... rest) {
        int total = base;
        for (int r : rest) total += r;
        return total;
    }

    public static void main(String[] args) {
        check(sum(1, 2, 3) == 6, "sum");
    }
}
