import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/for (int i = 0; i < 0; i++) {
            sum += 1;
        }
        if (!(sum == 0)) {
            throw new AssertionError(sum);
        }
    }
}
