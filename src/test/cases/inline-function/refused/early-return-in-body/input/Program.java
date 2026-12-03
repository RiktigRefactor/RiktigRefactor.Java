import java.util.*;

public class Program {
    static int clamp(int n) {
        if (n < 0) {
            return 0;
        }
        return n;
    }

    public static void main(String[] args) {
        int result = /*|*/clamp(-3);
        if (result != 0) {
            throw new AssertionError(result);
        }
    }
}
