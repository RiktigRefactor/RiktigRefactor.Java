public class Program {
    static int twice(int n) {
        int /*|*/doubled = n * 2;
        return doubled;
    }

    public static void main(String[] args) {
        if (twice(4) != 8) {
            throw new AssertionError();
        }
    }
}
