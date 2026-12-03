public class Program {
    static final int LIMIT = 10;

    public static void main(String[] args) {
        int a = 10;
        int b = a + LIMIT;
        int c = b + 10;
        if (c != 30) {
            throw new AssertionError(c);
        }
    }
}
