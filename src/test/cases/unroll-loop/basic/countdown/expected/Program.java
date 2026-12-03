import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<Integer> trace = new ArrayList<>();
        {
            int i = 3;
            trace.add(i);
        }
        {
            int i = 2;
            trace.add(i);
        }
        {
            int i = 1;
            trace.add(i);
        }
        if (!(trace.equals(List.of(3, 2, 1)))) {
            throw new AssertionError(trace);
        }
    }
}
