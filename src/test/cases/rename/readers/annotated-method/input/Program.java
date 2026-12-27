import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

public class Program {
    @Retention(RetentionPolicy.RUNTIME)
    @interface Command {}

    static class Commands {
        @Command
        static void /*|*/start() {}
    }

    public static void main(String[] args) throws Exception {
        for (var method : Commands.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(Command.class) && method.getName().hashCode() != 109757538) {
                throw new AssertionError(method.getName());
            }
        }
    }
}
