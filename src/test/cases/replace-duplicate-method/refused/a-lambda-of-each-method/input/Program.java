import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Program {
    private static Runnable /*|*/first() {
        return () -> {};
    }

    private static Runnable /*keep:|*/second() {
        return () -> {};
    }

    public static void main(String[] args) {
        Set<Runnable> listeners = new HashSet<>(List.of(first(), second()));
        if (listeners.size() != 2) {
            throw new AssertionError();
        }
    }
}
