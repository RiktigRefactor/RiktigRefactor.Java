import java.util.*;

public class Program {
    static int one() {
        return 1;
    }

    public static void main(String[] args) {
        int /*|*/result = one();
        if (result != 1) {
            throw new AssertionError(result);
        }
    }
}
