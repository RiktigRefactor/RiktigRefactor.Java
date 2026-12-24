public class Program {
    private static int /*|*/size() {
        return new int[] {3}.length;
    }

    private static int /*keep:|*/kept() {
        return new int[3].length;
    }

    public static void main(String[] args) {
        if (size() != 1 || kept() != 3) {
            throw new AssertionError();
        }
    }
}
