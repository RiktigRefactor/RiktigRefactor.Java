import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/for (int i = 0; i < 11; i++) {
            sum += 1;
        }
        if (!(sum == 11)) {
            throw new AssertionError(sum);
        }
    }
}
