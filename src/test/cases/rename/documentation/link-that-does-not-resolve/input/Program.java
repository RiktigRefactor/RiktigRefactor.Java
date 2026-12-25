/** See {@link #small(String)}, and {@link Unknown#small()}. */
public class Program {
    int /*|*/small() {
        return 1;
    }

    int any() {
        return small();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
