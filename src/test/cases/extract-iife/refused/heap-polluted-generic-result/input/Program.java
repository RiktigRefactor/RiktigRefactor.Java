import java.util.ArrayList;
import java.util.List;

public class Program {
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        List raw = new ArrayList();
        raw.add(42);
        List<String> polluted = raw;
        Object element = /*[*/polluted.get(0)/*]*/;
        if (!element.equals(42)) {
            throw new AssertionError(element);
        }
    }
}
