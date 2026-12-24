public class Program {
    static int /*keep:|*/sumOfSquares(int first, int second) {
        int a = first * first;
        int b = second * second;
        return a + b;
    }

    static int /*|*/squaresAdded(int left, int right) {
        int x = left * left;
        int y = right * right;
        return x + y;
    }

    public static void main(String[] args) {
        if (sumOfSquares(1, 2) != 5 || squaresAdded(3, 4) != 25) {
            throw new AssertionError();
        }
    }
}
