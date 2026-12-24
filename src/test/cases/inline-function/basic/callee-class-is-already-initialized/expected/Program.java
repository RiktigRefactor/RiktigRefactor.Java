import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Base {
        static {
            trace.add("Base initialized");
        }

        static int twice(int n) {
            return n * 2;
        }
    }

    static class Derived extends Base {
        static int six() {
            int n = 3;
            int result = n * 2;
            return result;
        }
    }

    public static void main(String[] args) {
        if (Derived.six() != 6 || !trace.equals(List.of("Base initialized"))) {
            throw new AssertionError(trace);
        }
    }
}
