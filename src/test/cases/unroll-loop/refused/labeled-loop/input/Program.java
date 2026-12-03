import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        outer:
        /*|*/for (int i = 0; i < 3; i++) {
            sum += i;
        }
        if (!(sum == 3)) {
            throw new AssertionError(sum);
        }
    }
}
