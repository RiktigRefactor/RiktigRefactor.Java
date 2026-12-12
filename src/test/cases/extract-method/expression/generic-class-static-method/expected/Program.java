import java.util.*;

public class Program {
    static class Box<T> {
        List<T> pair(T first, T second) {
            return Box.<T>listOf(first, second);
        }

        private static <T> ArrayList<T> listOf(T first, T second) {
            return new ArrayList<T>(List.of(first, second));
        }
    }

    public static void main(String[] args) {
        List<String> pair = new Box<String>().pair("a", "b");
        if (!pair.equals(List.of("a", "b"))) {
            throw new AssertionError(pair);
        }
    }
}
