import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.List;

public class Program {
    enum Level { LOW, HIGH }

    @Target(ElementType.TYPE_USE)
    @interface Size {
        int max();

        String text() default "";

        Level level() default Level.LOW;
    }

    static int twice(@Size(max = 3, text = "a \"b\"", level = Level.HIGH) String name, @Size(max = 4) int count, String @Size(max = 5) [] all) {
        interface Extracted { int apply(java.lang.@Program.Size(max = 3, text = "a \"b\"", level = Program.Level.HIGH) String nameArg, @Program.Size(max = 4) int countArg, java.lang.String @Program.Size(max = 5) [] allArg); }
        return ((Extracted) (nameArg, countArg, allArg) -> nameArg.length() * countArg + allArg.length).apply(name, count, all);
    }

    public static void main(String[] args) {
        if (twice("abc", 2, new String[] {"a"}) != 7) {
            throw new AssertionError();
        }
    }
}
