import java.util.*;

public class Program {
    public static void main(String[] args) {
        List<Integer> evens = new ArrayList<>();
        int limit = 6;
        collect(limit, evens);
        if (!evens.equals(List.of(0, 2, 4))) {
            throw new AssertionError(evens);
        }
    }

    private static void collect(int limit, List<Integer> evens) {
        for (int i = 0; i < limit; i++) {
            if (i % 2 == 0) {
                evens.add(i);
            }
        }
    }
}
