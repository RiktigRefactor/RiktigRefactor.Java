import /*[*/java.util.*/*]*/;

public class Program {
    public static void main(String[] args) {
        List<String> names = new ArrayList<>();
        if (!names.isEmpty()) {
            throw new AssertionError(names);
        }
    }
}
