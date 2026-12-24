import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Util {
        static int /*|*/twice(int n) {
            return n * 2;
        }
    }

    static int loud() {
        trace.add("Loud initialized");
        return 1;
    }

    interface Loud {
        int LEVEL = loud();

        default void speak() {}
    }

    static class Target implements Loud {}

    public static void main(String[] args) {
        int result = Util.twice(3);
        if (result != 6 || !trace.isEmpty()) {
            throw new AssertionError(trace);
        }
    }
}
