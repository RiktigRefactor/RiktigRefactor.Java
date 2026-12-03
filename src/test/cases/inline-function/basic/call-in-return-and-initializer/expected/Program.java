import java.util.*;

public class Program {
    static int square(int n) {
        return n * n;
    }

    static int sumOfSquares(int x, int y) {
        int first = square(x);
        int n = y;
        return (n * n) + first;
    }

    public static void main(String[] args) {
        if (sumOfSquares(2, 3) != 13) {
            throw new AssertionError();
        }
    }
}
