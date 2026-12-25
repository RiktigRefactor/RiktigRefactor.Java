import java.util.Map;

public class Program {
    public static void main(String[] args) {
        Map<String, Integer> counts = Map.of("a", 1);
        Map.Entry<String, Integer> entry = counts.entrySet().iterator().next();
        if (entry.getValue() != 1) {
            throw new AssertionError();
        }
    }
}
