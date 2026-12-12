import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        int sum = 0;
        int[] values = {1, 2, 3};
        int[] squares = new int[3];
        for (int i = 0; i < 3; i++) {
            squares[i] = extracted(values, i);
        }
        if (!Arrays.equals(squares, new int[] {1, 4, 9})) {
            throw new AssertionError(Arrays.toString(squares));
        }
    }

    private static int extracted(int[] values, int i) {
        return values[i] * values[i];
    }
}
