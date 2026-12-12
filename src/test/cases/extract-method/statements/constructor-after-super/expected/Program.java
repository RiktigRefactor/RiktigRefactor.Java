import java.util.*;

public class Program {
    static final List<String> trace = new ArrayList<>();
    final int value;

    Program(int start) {
        super();
        int next = start;
        next = traceAndDouble(next);
        value = next;
    }

    private static int traceAndDouble(int next) {
        trace.add("start " + next);
        next = next * 2;
        return next;
    }

    public static void main(String[] args) {
        int value = new Program(2).value;
        if (value != 4 || !trace.equals(List.of("start 2"))) {
            throw new AssertionError(value + " " + trace);
        }
    }
}
