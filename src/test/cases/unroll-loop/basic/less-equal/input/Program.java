import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/for (int i = 1; i <= 3; i++) {
            sum += i;
        }
        if (!(sum == 6)) {
            throw new AssertionError(sum);
        }
    }
}
