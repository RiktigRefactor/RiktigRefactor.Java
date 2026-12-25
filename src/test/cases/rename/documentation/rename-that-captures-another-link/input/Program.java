/** The method {@link #size()}, and {@link #size}. */
public class Program {
    int /*|*/width = 1;

    int size() {
        return width;
    }

    int any() {
        return size();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
