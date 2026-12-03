import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/for (int i = 0; i < 3; i++) {
            if (i == 1) {
                continue;
            }
            sum += i;
        }
        if (!(sum == 2)) {
            throw new AssertionError(sum);
        }
    }
}
