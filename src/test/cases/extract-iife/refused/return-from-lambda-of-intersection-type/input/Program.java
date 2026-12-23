import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.function.Supplier;

public class Program {
    static <T> T run(Supplier<T> supplier) {
        return supplier.get();
    }

    static Object f(int x) {
        var list = run(() -> {
            /*[*/if (x > 0) {
                return new ArrayList<String>();
            }
            return new LinkedList<String>();/*]*/
        });
        return list;
    }

    public static void main(String[] args) throws Exception {
        if (!f(1).equals(List.of())) {
            throw new AssertionError();
        }
    }
}
