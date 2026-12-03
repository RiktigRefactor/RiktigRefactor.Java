import java.util.*;

public class Program {
    static List<String> trace = new ArrayList<>();

    static int next() {
        trace.add("next");
        return 5;
    }

    static int twice(int n) {
        return n + n;
    }

    public static void main(String[] args) {
        int n = next();
        int result = n + n;
        if (result != 10 || !trace.equals(List.of("next"))) {
            throw new AssertionError(trace);
        }
    }
}
