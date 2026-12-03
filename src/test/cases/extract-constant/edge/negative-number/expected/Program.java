public class Program {
    static final int OFFSET = -5;

    public static void main(String[] args) {
        int base = 10;
        int v = base + OFFSET;
        if (v != 5) {
            throw new AssertionError(v);
        }
    }
}
