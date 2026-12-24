import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Util {
        static int /*|*/twice(int n) {
            return n * 2;
        }
    }

    static class Base {
        static {
            trace.add("Base initialized");
        }
    }

    static class Target extends Base {}

    public static void main(String[] args) {
        int result = Util.twice(3);
        if (result != 6 || !trace.isEmpty()) {
            throw new AssertionError(trace);
        }
    }
}
