import java.util.ArrayList;
import java.util.List;

public class Program {
    static List<String> log = new ArrayList<>();

    static void greet(boolean polite) {
        if (!polite) {
            return;
        }
        log.add("hello");
        log.add("welcome");
    }

    public static void main(String[] args) {
        greet(true);
        greet(false);
        if (!log.equals(List.of("hello", "welcome"))) {
            throw new AssertionError(log);
        }
    }
}
