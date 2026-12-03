import java.util.*;

public class Program {
    static List<String> trace = new ArrayList<>();

    static boolean check(int n) {
        trace.add("check");
        return n > 0;
    }

    public static void main(String[] args) {
        boolean skip = false;
        boolean result = skip && /*|*/check(1);
        if (result || !trace.isEmpty()) {
            throw new AssertionError(trace);
        }
    }
}
