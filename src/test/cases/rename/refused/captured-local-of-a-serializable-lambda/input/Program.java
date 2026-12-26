import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.util.function.Supplier;

public class Program {
    interface Task extends Supplier<String>, Serializable {}

    static Task lambda(String /*|*/captured) {
        return () -> captured;
    }

    /** What the serialized form has, by which it is found again. */
    static String nameOf(Task task) throws Exception {
        var form = task.getClass().getDeclaredMethod("writeReplace");
        form.setAccessible(true);
        return ((SerializedLambda) form.invoke(task)).getImplMethodName();
    }

    public static void main(String[] args) throws Exception {
        String form = nameOf(lambda(""));
        if (!form.equals("lambda$lambda$e62df66f$1")) {
            throw new AssertionError(form);
        }
    }
}
