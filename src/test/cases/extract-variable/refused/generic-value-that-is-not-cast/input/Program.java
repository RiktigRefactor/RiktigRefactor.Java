import java.util.ArrayList;
import java.util.List;

public class Program {
    static String textOf(Object value) {
        return "" + value;
    }

    static String first(List<String> list) {
        return textOf(/*[*/list.get(0)/*]*/);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        List numbers = new ArrayList();
        numbers.add(1);
        if (!Program.first(numbers).equals("1")) {
            throw new AssertionError();
        }
    }
}
