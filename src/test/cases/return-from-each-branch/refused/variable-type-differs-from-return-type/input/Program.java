import java.util.ArrayList;
import java.util.List;

public class Program {
    static Object pick(boolean flag) {
        double result = 0;
        /*|*/if (flag) {
            result = 1;
        } else {
            result = 2;
        }
        return result;
    }

    public static void main(String[] args) {
        if (!java.util.Objects.equals(pick(true), Double.valueOf(1))) {
            throw new AssertionError(String.valueOf(pick(true)));
        }
        if (!java.util.Objects.equals(pick(false), Double.valueOf(2))) {
            throw new AssertionError(String.valueOf(pick(false)));
        }

    }
}
