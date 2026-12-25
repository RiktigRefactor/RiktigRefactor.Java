import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

public class Program {
    @Retention(RetentionPolicy.RUNTIME)
    @interface Injected {}

    static int doubled(@Injected int /*|*/count) {
        return count * 2;
    }

    public static void main(String[] args) {
        int annotated = 0;
        for (var method : Program.class.getDeclaredMethods()) {
            for (var parameter : method.getParameters()) {
                annotated += parameter.isAnnotationPresent(Injected.class) ? 1 : 0;
            }
        }
        if (doubled(3) != 6 || annotated != 1) {
            throw new AssertionError(annotated);
        }
    }
}
