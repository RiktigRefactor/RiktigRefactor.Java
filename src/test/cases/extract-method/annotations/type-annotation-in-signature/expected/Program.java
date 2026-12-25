import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;

public class Program {
    @Target(ElementType.TYPE_USE)
    @interface NonNull {}

    public static void main(String[] args) {
        List<@NonNull String> names = new ArrayList<>(List.of("a"));
        int count = extracted(names);
        if (count != 1) {
            throw new AssertionError(count);
        }
    }

    private static int extracted(List<@Program.NonNull String> names) {
        return names.size();
    }
}
