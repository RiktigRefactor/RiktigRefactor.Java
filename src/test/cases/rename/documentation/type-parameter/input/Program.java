public class Program {
    /**
     * @param value a value
     * @param <T> its type
     */
    static </*|*/T> T same(T value) {
        return value;
    }

    int any() {
        return same(1);
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
