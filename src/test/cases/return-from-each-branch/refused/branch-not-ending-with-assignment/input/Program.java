import java.util.ArrayList;
import java.util.List;

public class Program {
    static int pick(boolean flag, List<String> trace) {
        int result = 7;
        /*|*/if (flag) {
            result = 1;
            trace.add("done");
        } else {
            result = 2;
        }
        return result;
    }

    public static void main(String[] args) {
        List<String> trace = new ArrayList<>();
        if (!java.util.Objects.equals(pick(true, trace), 1)) {
            throw new AssertionError(String.valueOf(pick(true, trace)));
        }
        if (!java.util.Objects.equals(trace, List.of("done"))) {
            throw new AssertionError(String.valueOf(trace));
        }

    }
}
