import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class Program {
    int /*|*/form() {
        return 1;
    }

    public static void main(String[] args) throws Throwable {
        var handle = MethodHandles.lookup().bind(new Program(), "form", MethodType.methodType(int.class));
        if ((int) handle.invokeExact() != 1) {
            throw new AssertionError();
        }
    }
}
