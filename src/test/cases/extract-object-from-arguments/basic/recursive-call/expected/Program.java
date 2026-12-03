public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int countDown(State state, int step) {
        int n = state.n();
        int total = state.total();
        if (n <= 0) {
            return total;
        }
        return countDown(new State(n - step, total + n), step);
    }

    record State(int n, int total) {}

    public static void main(String[] args) {
        check(countDown(new State(4, 0), 1) == 10, "countDown");
    }
}
