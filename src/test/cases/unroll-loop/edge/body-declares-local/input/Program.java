import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        int sum = 0;
        /*|*/for (int i = 0; i < 3; i++) {
            int doubled = i * 2;
            sum += doubled;
        }
        if (!(sum == 6)) {
            throw new AssertionError(sum);
        }
    }
}
