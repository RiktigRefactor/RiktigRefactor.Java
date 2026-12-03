public class Program {
    static int factorial(int n) {
        return n <= 1 ? 1 : n * factorial(n - 1);
    }

    public static void main(String[] args) {
        if (factorial(5) != 120 || factorial(4) != 24) {
            throw new AssertionError();
        }
    }
}
