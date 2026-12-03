import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        {
            int i = 1;
            sum += i;
        }
        {
            int i = 2;
            sum += i;
        }
        {
            int i = 3;
            sum += i;
        }
        if (!(sum == 6)) {
            throw new AssertionError(sum);
        }
    }
}
