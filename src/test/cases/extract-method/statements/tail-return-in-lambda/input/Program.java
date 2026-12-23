import java.util.function.Function;

public class Program {
    static Object apply(Function<Integer, Object> function, int x) {
        return function.apply(x);
    }

    static Object f(int x) {
        return apply(y -> {
            /*[*/if (y > 0) {
                return 1;
            }
            return 2L;/*]*/
        }, x);
    }

    public static void main(String[] args) throws Exception {
        if (!f(1).equals(1) || !f(0).equals(2L)) {
            throw new AssertionError();
        }
    }
}
