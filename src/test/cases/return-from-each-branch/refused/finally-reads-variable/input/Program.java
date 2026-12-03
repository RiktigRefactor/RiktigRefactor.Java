import java.util.ArrayList;
import java.util.List;

public class Program {
    static int pick(boolean flag, List<Integer> trace) {
        int result = 0;
        try {
            /*|*/if (flag) {
                result = 1;
            } else {
                result = 2;
            }
            return result;
        } finally {
            trace.add(result);
        }
    }

    public static void main(String[] args) {
        List<Integer> trace = new ArrayList<>();
        if (!java.util.Objects.equals(pick(true, trace), 1)) {
            throw new AssertionError(String.valueOf(pick(true, trace)));
        }
        if (!java.util.Objects.equals(trace, List.of(1))) {
            throw new AssertionError(String.valueOf(trace));
        }

    }
}
