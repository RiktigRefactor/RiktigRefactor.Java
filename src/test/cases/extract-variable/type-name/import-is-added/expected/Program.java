package app;

import java.util.Map;
import java.util.Set;

public class Program {
    public static void main(String[] args) {
        Map<String, Integer> counts = Map.of("a", 1);
        Set<String> names = counts.keySet();
        if (names.size() != 1) {
            throw new AssertionError();
        }
    }
}
