/**
 * See {@link #tiny()}, {@linkplain Program#tiny() the small one}, {@link #small(int)} and {@link #tiny}.
 *
 * @see #tiny()
 * @see Program#small(int)
 * @see "small"
 */
public class Program {
    private int tiny() {
        return 1;
    }

    /** Not {@link #tiny()}, but {@code small()}. */
    private int small(int size) {
        return size;
    }

    /** {@link
     * #tiny() broken over lines} and {@link Inner#small()}. */
    int any() {
        return tiny() * small(1) + new Inner().small();
    }

    static class Inner {
        /** {@link Program#tiny()} */
        int small() {
            return 0;
        }
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
