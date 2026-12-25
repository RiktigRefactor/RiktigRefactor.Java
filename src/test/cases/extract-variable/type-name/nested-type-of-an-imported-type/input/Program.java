import java.util.Map;

public class Program {
    public static void main(String[] args) {
        Map<String, Integer> counts = Map.of("a", 1);
        if (/*[*/counts.entrySet().iterator().next()/*]*/.getValue() != 1) {
            throw new AssertionError();
        }
    }
}
