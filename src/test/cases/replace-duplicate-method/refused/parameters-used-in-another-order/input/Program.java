public class Program {
    static int /*keep:|*/minus(int a, int b) {
        return a - b;
    }

    static int /*|*/reverseMinus(int x, int y) {
        return y - x;
    }

    public static void main(String[] args) {
        if (minus(5, 3) != 2 || reverseMinus(5, 3) != -2) {
            throw new AssertionError();
        }
    }
}
