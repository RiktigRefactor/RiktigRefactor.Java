import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        int count = 0;
        count++;
        int next = extracted(count);
        if (next != 2) {
            throw new AssertionError(next);
        }
    }

    private static int extracted(int count) {
        return count + 1;
    }
}
