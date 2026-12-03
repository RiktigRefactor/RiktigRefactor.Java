public class Program {
    public static void main(String[] args) {
        int r = new Inner().scale(3);
        if (r != 21) {
            throw new AssertionError(r);
        }
    }

    static class Inner {
        static final int FACTOR = 7;

        int scale(int x) {
            return x * FACTOR;
        }
    }
}
