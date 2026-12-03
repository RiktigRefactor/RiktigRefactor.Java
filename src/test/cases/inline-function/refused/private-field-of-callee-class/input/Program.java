import java.util.*;

class Counter {
    private static int step = 3;

    static int advance(int n) {
        return n + step;
    }
}

public class Program {
    public static void main(String[] args) {
        int result = Counter./*|*/advance(1);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
