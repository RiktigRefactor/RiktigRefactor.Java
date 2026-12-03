import java.util.*;

public class Program {
    static long widen(int n) {
        return n;
    }

    public static void main(String[] args) {
        long result = /*|*/widen(1_500_000_000) * 2;
        if (result != 3_000_000_000L) {
            throw new AssertionError(result);
        }
    }
}
