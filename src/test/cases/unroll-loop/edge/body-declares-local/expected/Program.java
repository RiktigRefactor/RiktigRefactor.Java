import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        {
            int i = 0;
            int doubled = i * 2;
            sum += doubled;
        }
        {
            int i = 1;
            int doubled = i * 2;
            sum += doubled;
        }
        {
            int i = 2;
            int doubled = i * 2;
            sum += doubled;
        }
        if (!(sum == 6)) {
            throw new AssertionError(sum);
        }
    }
}
