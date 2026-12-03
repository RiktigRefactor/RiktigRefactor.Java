import java.util.*;

public class Program {
    static List<String> trace = new ArrayList<>();

    static void note() {
        trace.add("n");
    }

    public static void main(String[] args) {
        if (args.length == 0) /*|*/note();
        if (trace.size() != 1) {
            throw new AssertionError(trace);
        }
    }
}
