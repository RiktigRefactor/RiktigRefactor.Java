public class Program {
    static final int ONE = 1; // stays

    /** Triples a value. */
    static int thrice(int value) {
        return value * 3;
    }

    static class Target {
        // Target has one member.
        static final int TWO = 2;

        /** Doubles a value. */

        // TODO: more
        @Deprecated
        static int twice(int value) {
            return value * 2;
        } // end of twice
    }

    public static void main(String[] args) {
        if (!(Program.Target.twice(2) == 4 && thrice(1) == 3)) {
            throw new AssertionError();
        }
    }
}
