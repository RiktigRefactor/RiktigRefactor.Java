public class Program {
    static int twice(int /*|*/n) {
        return n * 2;
    }

    public static void main(String[] args) {
        int local = 4;
        if (twice(local) != 8) {
            throw new AssertionError();
        }
    }
}
