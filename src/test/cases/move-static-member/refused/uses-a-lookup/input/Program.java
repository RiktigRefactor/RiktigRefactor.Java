import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class Program {
    private static int secret() {
        return 5;
    }

    static int /*|*/reveal() throws Throwable {
        return (int) MethodHandles.lookup()
                .findStatic(Program.class, "secret", MethodType.methodType(int.class))
                .invoke();
    }

    public static void main(String[] args) throws Throwable {
        if (reveal() != 5) {
            throw new AssertionError();
        }
    }
}
