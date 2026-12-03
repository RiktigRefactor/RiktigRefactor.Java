import java.util.*;

public class Program {
    static int sum(int a, int b) {
        return a + b;
    }

    public static void main(String[] args) {
        int a = 3;
        int b = 4;
        int result = (a + b) * 2;
        if (result != 14) {
            throw new AssertionError(result);
        }
    }
}
