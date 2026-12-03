import java.util.ArrayList;
import java.util.List;

public class Program {
    static List<String> trace = new ArrayList<>();

    static void run(boolean flag) {
        /*|*/if (flag) {
            trace.add("inside");
        }
        trace.add("after");
    }

    public static void main(String[] args) {
        run(false);
        if (!trace.equals(List.of("after"))) {
            throw new AssertionError(trace);
        }
    }
}
