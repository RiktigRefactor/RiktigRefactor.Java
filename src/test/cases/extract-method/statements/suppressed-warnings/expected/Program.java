import java.util.ArrayList;
import java.util.List;

public class Program {
    @Deprecated
    @SuppressWarnings("rawtypes")
    public static void main(String[] args) {
        Object names = new ArrayList<>(List.of("a"));
        @SuppressWarnings("unchecked")
        List<String> copy = extracted(names);
        if (!copy.equals(List.of("a"))) {
            throw new AssertionError(copy);
        }
    }

    @SuppressWarnings({"unchecked", "deprecation", "rawtypes"})
    private static ArrayList<String> extracted(Object names) {
        return new ArrayList<>((List<String>) names);
    }
}
