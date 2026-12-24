import java.util.List;

public class Program {

    private static long longWords(List<String> all) {
        return all.stream().filter(w -> w.length() > 3).map(String::trim).count();
    }

    public static void main(String[] args) {
        if (longWords(List.of("a", "word")) + longWords(List.of("other")) != 2) {
            throw new AssertionError();
        }
    }
}
