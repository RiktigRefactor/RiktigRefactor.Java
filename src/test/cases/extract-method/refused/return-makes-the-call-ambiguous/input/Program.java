import java.util.concurrent.Callable;
import java.util.function.Supplier;

public class Program {
    static String m(Supplier<Supplier<Integer>> s, Object o) {
        return "supplier";
    }

    static String m(Callable<Object> c, String o) {
        return "callable";
    }

    static String f(int x) {
        return m(() -> {
            /*[*/if (x > 0) {
                return null;
            }
            return () -> 1;/*]*/
        }, "");
    }

    public static void main(String[] args) throws Exception {
        if (!f(1).equals("supplier")) {
            throw new AssertionError();
        }
    }
}
