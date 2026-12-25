public class Program {
    static final int ONE = 1; // stays

    /** Doubles a value. */

    // TODO: more
    @Deprecated
    static int /*|*/twice(int value) {
        return value * 2;
    } // end of twice

    /** Triples a value. */
    static int thrice(int value) {
        return value * 3;
    }

    static class Target {
        // Target has one member.
        static final int TWO = 2;
    }

    public static void main(String[] args) {
        if (!(twice(2) == 4 && thrice(1) == 3)) {
            throw new AssertionError();
        }
    }
}
