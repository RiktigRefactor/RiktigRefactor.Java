import java.util.*;

public class Program {
    static <T> T same(T value) {
        return value;
    }

    public static void main(String[] args) {
        String result = /*|*/same("a");
        if (!result.equals("a")) {
            throw new AssertionError(result);
        }
    }
}
