import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        sum /*|*/+= 1;
        if (!(sum == 1)) {
            throw new AssertionError(sum);
        }
    }
}
