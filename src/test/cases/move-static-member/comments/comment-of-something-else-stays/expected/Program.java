public class Program {
    static final int ONE = 1; // one

    // ---- Numbers ----

    /** Triples a value. */
    static int thrice(int value) {
        return value * 3;
    }

    static class Target {
        // Doubles a value.
        // Not more.
        static int twice(int value) {
            return value * 2;
        }
    }

    public static void main(String[] args) {
        if (!(Program.Target.twice(2) == 4 && thrice(1) == 3)) {
            throw new AssertionError();
        }
    }
}
