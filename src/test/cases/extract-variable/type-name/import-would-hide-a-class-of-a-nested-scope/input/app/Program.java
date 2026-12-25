package app;

import java.util.Map;

public class Program {
    public static void main(String[] args) {
        Map<String, Integer> counts = Map.of("a", 1);
        if (/*[*/counts.keySet()/*]*/.size() != 1 || new Other().set().size() != 7) {
            throw new AssertionError();
        }
    }
}

class Other {
    Set set() {
        return new Set();
    }
}
