import java.util.ArrayList;
import java.util.List;

public class Program {
    static int pick(boolean flag) {
        var result = 0;
        if (flag) {
            return 1;
        } else {
            return 2;
        }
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
