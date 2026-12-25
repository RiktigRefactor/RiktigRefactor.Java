import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.List;

public class Program {
    @Target(ElementType.TYPE_USE)
    @interface NonNull {}

    static int sizePlusThree(List<@NonNull String> names) {
        return ((java.util.function.ToIntFunction<java.util.List<java.lang.@Program.NonNull String>>) (namesArg) -> namesArg.size() + 3).applyAsInt(names);
    }

    public static void main(String[] args) {
        if (sizePlusThree(List.of("abc")) != 4) {
            throw new AssertionError();
        }
    }
}
