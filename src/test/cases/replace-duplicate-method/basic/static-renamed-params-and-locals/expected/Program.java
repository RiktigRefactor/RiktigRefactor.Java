public class Program {
    static int sumOfSquares(int first, int second) {
        int a = first * first;
        int b = second * second;
        return a + b;
    }

    public static void main(String[] args) {
        if (sumOfSquares(1, 2) != 5 || sumOfSquares(3, 4) != 25) {
            throw new AssertionError();
        }
    }
}
