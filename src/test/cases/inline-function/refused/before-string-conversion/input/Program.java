import java.util.ArrayList;
import java.util.List;

public class Program {
    static String emptied(List<Integer> list) {
        list.clear();
        return "!";
    }

    static String both(List<Integer> numbers) {
        return numbers + /*|*/emptied(numbers);
    }

    public static void main(String[] args) {
        if (!both(new ArrayList<>(List.of(1, 2))).equals("[1, 2]!")) {
            throw new AssertionError();
        }
    }
}
