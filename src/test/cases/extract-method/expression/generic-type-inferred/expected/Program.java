import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        List<String> names = extracted();
        names.add("c");
        if (names.size() != 3) {
            throw new AssertionError(names);
        }
    }

    private static ArrayList<String> extracted() {
        return new ArrayList<>(List.of("a", "b"));
    }
}
