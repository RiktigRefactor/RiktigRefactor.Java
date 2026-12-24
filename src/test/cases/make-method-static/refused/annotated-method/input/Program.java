import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

public class Program {
    @Retention(RetentionPolicy.RUNTIME)
    @interface Run {}

    static class Task {
        @Run
        int /*|*/answer() {
            return 42;
        }
    }

    public static void main(String[] args) {
        int sum = 0;
        for (var method : Task.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(Run.class) && method.getParameterCount() == 0) {
                try {
                    sum += (int) method.invoke(new Task());
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            }
        }
        if (sum != 42 || new Task().answer() != 42) {
            throw new AssertionError(sum);
        }
    }
}
