import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Source {
        static List<String> /*|*/names = new ArrayList<>();
    }

    static class Target {}

    public static void main(String[] args) {
        Source.names.add("a");
        if (Source.names.size() != 1) {
            throw new AssertionError();
        }
    }
}
