import java.util.*;

public class Program {
    static List<String> trace = new ArrayList<>();

    static int first() {
        trace.add("first");
        return 1;
    }

    static int second(int n) {
        trace.add("second");
        return n + 1;
    }

    public static void main(String[] args) {
        int result = first() + /*|*/second(1);
        if (result != 3 || !trace.equals(List.of("first", "second"))) {
            throw new AssertionError(trace);
        }
    }
}
