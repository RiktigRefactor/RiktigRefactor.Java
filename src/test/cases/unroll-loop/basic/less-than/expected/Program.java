import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        {
            int i = 0;
            sum += i * 10;
        }
        {
            int i = 1;
            sum += i * 10;
        }
        {
            int i = 2;
            sum += i * 10;
        }
        if (!(sum == 30)) {
            throw new AssertionError(sum);
        }
    }
}
