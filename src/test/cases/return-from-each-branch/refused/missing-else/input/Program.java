import java.util.ArrayList;
import java.util.List;

public class Program {
    static int pick(boolean flag) {
        int result = 7;
        /*|*/if (flag) {
            result = 1;
        }
        return result;
    }

    public static void main(String[] args) {
        if (!java.util.Objects.equals(pick(true), 1)) {
            throw new AssertionError(String.valueOf(pick(true)));
        }
        if (!java.util.Objects.equals(pick(false), 7)) {
            throw new AssertionError(String.valueOf(pick(false)));
        }

    }
}
