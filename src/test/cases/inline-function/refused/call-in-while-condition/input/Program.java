import java.util.*;

public class Program {
    static int limit(int n) {
        return n + 1;
    }

    public static void main(String[] args) {
        int i = 0;
        while (i < /*|*/limit(2)) {
            i++;
        }
        if (i != 3) {
            throw new AssertionError(i);
        }
    }
}
