public class Program {
    /** The number {@value}. */
    static final int /*|*/FIRST = 1;

    /**
     * Gives {@value #FIRST}.
     *
     * {@snippet :
     *   int one = FIRST; // @link substring="FIRST" target="#FIRST"
     * }
     */
    int any() {
        return FIRST;
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
