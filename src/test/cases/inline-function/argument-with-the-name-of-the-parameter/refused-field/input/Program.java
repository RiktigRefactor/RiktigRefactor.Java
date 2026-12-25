public class Program {
    static int c = 3;

    static int doubled(int c) {
        return c * 2;
    }

    public static void main(String[] args) {
        int result = /*|*/doubled(c);
        if (result != 6) {
            throw new AssertionError(result);
        }
    }
}
