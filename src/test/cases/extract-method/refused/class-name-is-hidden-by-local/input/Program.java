import java.util.*;

public class Program {
    static <T> T first(List<T> Program) {
        return /*[*/Program.get(0)/*]*/;
    }

    public static void main(String[] args) {
        String first = first(List.of("a"));
        if (!first.equals("a")) {
            throw new AssertionError(first);
        }
    }
}
