import java.lang.invoke.MethodHandles;

public class Program {
    static Class<?> /*|*/caller(Order order) {
        return MethodHandles.lookup().lookupClass();
    }

    public static void main(String[] args) {
        if (caller(new Order()) != Program.class) {
            throw new AssertionError();
        }
    }
}
