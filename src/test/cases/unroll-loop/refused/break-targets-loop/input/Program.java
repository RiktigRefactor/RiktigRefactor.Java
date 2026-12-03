import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/for (int i = 0; i < 3; i++) {
            if (i == 2) {
                break;
            }
            sum += i;
        }
        if (!(sum == 1)) {
            throw new AssertionError(sum);
        }
    }
}
