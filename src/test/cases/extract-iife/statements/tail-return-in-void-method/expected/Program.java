public class Program {
    static int printed = 0;

    static void f(int x) {
        ((java.util.function.IntConsumer) (xArg) -> { if (xArg > 0) {
            return;
        }
        printed++; }).accept(x);
    }

    public static void main(String[] args) throws Exception {
        f(1);
        f(-1);
        if (printed != 1) {
            throw new AssertionError();
        }
    }
}
