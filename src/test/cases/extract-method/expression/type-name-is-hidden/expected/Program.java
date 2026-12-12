import java.util.*;

public class Program {
    static class List {}

    static int sizePlusOne(java.util.List<String> items) {
        return plusOne(items);
    }

    private static int plusOne(java.util.List<java.lang.String> items) {
        return items.size() + 1;
    }

    public static void main(String[] args) {
        int result = sizePlusOne(new ArrayList<>());
        if (result != 1) {
            throw new AssertionError(result);
        }
    }
}
