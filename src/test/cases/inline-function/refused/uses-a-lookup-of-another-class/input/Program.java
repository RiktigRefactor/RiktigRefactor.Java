import java.lang.invoke.MethodHandles;

public class Program {
    public static void main(String[] args) {
        Class<?> found = Order./*|*/caller();
        if (found != Order.class) {
            throw new AssertionError(MethodHandles.class);
        }
    }
}
