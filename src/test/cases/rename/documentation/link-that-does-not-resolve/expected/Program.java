/** See {@link #small(String)}, and {@link Unknown#small()}. */
public class Program {
    int tiny() {
        return 1;
    }

    int any() {
        return tiny();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
