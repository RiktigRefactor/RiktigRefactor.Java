public class Program {
    static int /*keep:|*/factorial(int n) {
        return n <= 1 ? 1 : n * factorial(n - 1);
    }

    static int /*|*/fact(int k) {
        return k <= 1 ? 1 : k * fact(k - 1);
    }

    public static void main(String[] args) {
        if (factorial(5) != 120 || fact(4) != 24) {
            throw new AssertionError();
        }
    }
}
