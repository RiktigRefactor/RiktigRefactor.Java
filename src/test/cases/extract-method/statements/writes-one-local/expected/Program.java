import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        int total = 1;
        total = extracted(total);
        if (total != 2) {
            throw new AssertionError(total);
        }
    }

    private static int extracted(int total) {
        total = total + 1;
        return total;
    }
}
