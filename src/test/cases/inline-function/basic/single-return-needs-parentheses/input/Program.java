import java.util.*;

public class Program {
    static int sum(int a, int b) {
        return a + b;
    }

    public static void main(String[] args) {
        int result = /*|*/sum(3, 4) * 2;
        if (result != 14) {
            throw new AssertionError(result);
        }
    }
}
