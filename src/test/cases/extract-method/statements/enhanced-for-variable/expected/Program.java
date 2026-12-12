import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        List<String> out = new ArrayList<>();
        for (String word : List.of("a", "b")) {
            extracted(out, word);
        }
        if (!out.equals(List.of("A", "B"))) {
            throw new AssertionError(out);
        }
    }

    private static void extracted(List<String> out, String word) {
        out.add(word.toUpperCase());
    }
}
