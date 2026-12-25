public class Program {
    /** The number {@value}. */
    static final int ONE = 1;

    /**
     * Gives {@value #ONE}.
     *
     * {@snippet :
     *   int one = FIRST; // @link substring="FIRST" target="#FIRST"
     * }
     */
    int any() {
        return ONE;
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
