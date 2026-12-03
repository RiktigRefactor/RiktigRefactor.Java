import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/while (sum < 3) {
            sum++;
        }
        if (!(sum == 3)) {
            throw new AssertionError(sum);
        }
    }
}
