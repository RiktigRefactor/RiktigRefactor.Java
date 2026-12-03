import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        int limit = 3;
        /*|*/for (int i = 0; i < limit; i++) {
            sum += 1;
        }
        if (!(sum == 3)) {
            throw new AssertionError(sum);
        }
    }
}
