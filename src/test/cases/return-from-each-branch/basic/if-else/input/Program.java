import java.util.ArrayList;
import java.util.List;

public class Program {
    static int pick(boolean flag) {
        int result = 0;
        /*|*/if (flag) {
            result = 1;
        } else {
            result = 2;
        }
        return result;
    }

    public static void main(String[] args) {
        if (!java.util.Objects.equals(pick(true), 1)) {
            throw new AssertionError(String.valueOf(pick(true)));
        }
        if (!java.util.Objects.equals(pick(false), 2)) {
            throw new AssertionError(String.valueOf(pick(false)));
        }

    }
}
