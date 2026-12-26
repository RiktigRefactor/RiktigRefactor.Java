import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.util.function.Supplier;

public class Program {
    interface Task extends Supplier<String>, Serializable {}

    static String /*|*/text() {
        return "text";
    }

    static Task reference() {
        return Program::text;
    }

    /** What the serialized form has, by which it is found again. */
    static String nameOf(Task task) throws Exception {
        var form = task.getClass().getDeclaredMethod("writeReplace");
        form.setAccessible(true);
        return ((SerializedLambda) form.invoke(task)).getImplMethodName();
    }

    public static void main(String[] args) throws Exception {
        String form = nameOf(reference());
        if (!form.equals("text")) {
            throw new AssertionError(form);
        }
    }
}
