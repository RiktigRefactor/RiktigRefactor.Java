public class Program {
    /** See {@link #twice(int)} and {@link Target}. */
    int any() {
        return twice(1) - 1;
    }

    static int /*|*/twice(int value) {
        return value * 2;
    }

    static class Target {}

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
