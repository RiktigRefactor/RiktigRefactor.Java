import static java.util.Map.of;

import java.util.Map.Entry;

public class Program {
    static Entry<String, Integer> first;

    public static void main(String[] args) {
        if (/*[*/of("a", 1).entrySet().iterator().next()/*]*/.getValue() != 1) {
            throw new AssertionError();
        }
    }
}
