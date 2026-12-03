import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<String> names = new ArrayList<>(List.of("a", "b"));
        String result = "small";
        int nameCount = names.size();
        if (nameCount > 1) {
            result = "big";
        }
        if (!result.equals("big")) {
            throw new AssertionError(result);
        }
    }
}
