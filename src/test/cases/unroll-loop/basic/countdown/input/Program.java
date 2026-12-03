import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<Integer> trace = new ArrayList<>();
        /*|*/for (int i = 3; i > 0; i--) {
            trace.add(i);
        }
        if (!(trace.equals(List.of(3, 2, 1)))) {
            throw new AssertionError(trace);
        }
    }
}
