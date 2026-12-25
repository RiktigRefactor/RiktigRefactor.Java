/**
 * See {@link #small()}, {@linkplain Program#small() the small one}, {@link #small(int)} and {@link #small}.
 *
 * @see #small()
 * @see Program#small(int)
 * @see "small"
 */
public class Program {
    private int /*|*/small() {
        return 1;
    }

    /** Not {@link #small()}, but {@code small()}. */
    private int small(int size) {
        return size;
    }

    /** {@link
     * #small() broken over lines} and {@link Inner#small()}. */
    int any() {
        return small() * small(1) + new Inner().small();
    }

    static class Inner {
        /** {@link Program#small()} */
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
