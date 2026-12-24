import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        {
            int i = 0;
            sum += i;
        }
        {
            int i = 1;
            sum += i;
        }
        {
            int i = 2;
            sum += i;
        }
        if (!(sum == 3)) {
            throw new AssertionError(sum);
        }
    }
}
