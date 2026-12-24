public class Program {
    static boolean isInterned(final int /*|*/x) {
        return "v" + x == "v1";
    }

    public static void main(String[] args) {
        if (isInterned(1)) {
            throw new AssertionError();
        }
    }
}
