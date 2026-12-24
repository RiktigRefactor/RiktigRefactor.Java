import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Other {
        static {
            trace.add("Other initialized");
        }

        static int twice(int n) {
            return n * 2;
        }
    }

    public static void main(String[] args) {
        int result = Other./*|*/twice(3);
        if (result != 6 || !trace.equals(List.of("Other initialized"))) {
            throw new AssertionError(trace);
        }
    }
}
