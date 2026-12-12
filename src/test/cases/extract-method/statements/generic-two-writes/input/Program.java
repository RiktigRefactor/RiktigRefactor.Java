import java.util.*;

public class Program {
    static <T> T last(List<T> items) {
        T current = null;
        int index = 0;
        /*[*/index = items.size() - 1;
        current = items.get(index);/*]*/
        if (index != 1) {
            throw new AssertionError(index);
        }
        return current;
    }

    public static void main(String[] args) {
        String last = last(List.of("a", "b"));
        if (!last.equals("b")) {
            throw new AssertionError(last);
        }
    }
}
