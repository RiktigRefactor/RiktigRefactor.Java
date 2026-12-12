import java.util.*;

public class Program {
    static <T> T last(List<T> items) {
        T current = null;
        int index = 0;
        var findResult = Program.<T>find(index, items, current);
        index = findResult.index();
        current = findResult.current();
        if (index != 1) {
            throw new AssertionError(index);
        }
        return current;
    }

    private static <T> FindResult<T> find(int index, List<T> items, T current) {
        index = items.size() - 1;
        current = items.get(index);
        return new FindResult<T>(index, current);
    }

    private record FindResult<T>(int index, T current) {}

    public static void main(String[] args) {
        String last = last(List.of("a", "b"));
        if (!last.equals("b")) {
            throw new AssertionError(last);
        }
    }
}
