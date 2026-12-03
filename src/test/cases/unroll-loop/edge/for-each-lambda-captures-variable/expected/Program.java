import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<Runnable> tasks = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        {
            String word = "x";
            tasks.add(() -> seen.add(word));
        }
        {
            String word = "y";
            tasks.add(() -> seen.add(word));
        }
        tasks.forEach(Runnable::run);
        if (!(seen.equals(List.of("x", "y")))) {
            throw new AssertionError(seen);
        }
    }
}
