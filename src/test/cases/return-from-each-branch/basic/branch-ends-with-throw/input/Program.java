import java.util.ArrayList;
import java.util.List;

public class Program {
    static int parse(String text) {
        int result = 0;
        /*|*/if (text.isEmpty()) {
            throw new IllegalArgumentException("empty");
        } else {
            result = text.length();
        }
        return result;
    }

    public static void main(String[] args) {
        boolean thrown = false;
        try {
            parse("");
        } catch (IllegalArgumentException e) {
            thrown = true;
        }
        if (!thrown) {
            throw new AssertionError();
        }
        if (!java.util.Objects.equals(parse("abc"), 3)) {
            throw new AssertionError(String.valueOf(parse("abc")));
        }

    }
}
