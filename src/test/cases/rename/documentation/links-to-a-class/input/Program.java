/** {@link Sign}, {@link Program.Sign#Sign(int)}, {@link #read(Sign, Sign[])} and {@link Sign#value}. */
public class Program {
    static class /*|*/Sign extends RuntimeException {
        final int value;

        /** @see Sign */
        Sign(int value) {
            this.value = value;
        }
    }

    /**
     * Reads.
     *
     * @throws Sign never
     * @throws Program.Sign never either
     */
    static int read(Sign first, Sign[] others) throws Sign {
        return first.value;
    }

    int any() {
        return read(new Sign(1), new Sign[0]);
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
