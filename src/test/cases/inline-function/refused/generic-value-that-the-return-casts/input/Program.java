import java.util.ArrayList;
import java.util.List;

public class Program {
    static List<String> list = new ArrayList<>();

    static String head() {
        return list.get(0);
    }

    static void ignore(Object value) {}

    static void use() {
        ignore(/*|*/head());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        ((List) list).add(1);
        try {
            use();
        } catch (ClassCastException expected) {
            return;
        }
        throw new AssertionError();
    }
}
