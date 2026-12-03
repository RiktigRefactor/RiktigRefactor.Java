import java.util.*;

public class Program {
    static int sum(int a, int b) {
        return a + b;
    }

    public static void main(String[] args) {
        int a = 10;
        int result = /*|*/sum(a, 4);
        if (result != 14) {
            throw new AssertionError(result);
        }
    }
}
