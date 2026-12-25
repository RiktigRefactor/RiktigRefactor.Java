import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.List;

public class Program {
    @Target(ElementType.TYPE_USE)
    @interface NonNull {}

    static <T extends @NonNull CharSequence> int twice(T name) {
        return ((java.util.function.ToIntFunction<T>) (nameArg) -> nameArg.length() * 2).applyAsInt(name);
    }

    public static void main(String[] args) {
        if (twice("abc") != 6) {
            throw new AssertionError();
        }
    }
}
