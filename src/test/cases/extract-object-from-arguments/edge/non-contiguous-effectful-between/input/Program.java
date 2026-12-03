import java.util.ArrayList;
import java.util.List;

public class Program {
    static List<String> trace = new ArrayList<>();
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int tick(String name, int value) {
        trace.add(name);
        return value;
    }

    static int /*|*/combine(int first, int middle, int last) {
        return first * 100 + middle * 10 + last;
    }

    public static void main(String[] args) {
        int result = combine(tick("first", 1), tick("middle", 2), tick("last", 3));
        check(result == 123 && trace.equals(List.of("first", "middle", "last")), trace);
    }
}
