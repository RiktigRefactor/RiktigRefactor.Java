/** {@link Mark}, {@link Program.Mark#Mark(int)}, {@link #read(Mark, Mark[])} and {@link Mark#value}. */
public class Program {
    static class Mark extends RuntimeException {
        final int value;

        /** @see Mark */
        Mark(int value) {
            this.value = value;
        }
    }

    /**
     * Reads.
     *
     * @throws Mark never
     * @throws Program.Mark never either
     */
    static int read(Mark first, Mark[] others) throws Mark {
        return first.value;
    }

    int any() {
        return read(new Mark(1), new Mark[0]);
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
