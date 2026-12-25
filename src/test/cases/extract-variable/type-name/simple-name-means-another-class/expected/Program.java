import java.util.Map;

public class Program {
    static class Set {}

    public static void main(String[] args) {
        Map<String, Integer> counts = Map.of("a", 1);
        java.util.Set<String> names = counts.keySet();
        if (names.size() != 1 || new Set() == null) {
            throw new AssertionError();
        }
    }
}
