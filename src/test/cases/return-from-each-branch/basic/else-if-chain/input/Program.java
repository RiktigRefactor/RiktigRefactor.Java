import java.util.ArrayList;
import java.util.List;

public class Program {
    static String name(int n) {
        String result = "";
        /*|*/if (n < 0) {
            result = "negative";
        } else if (n == 0) {
            result = "zero";
        } else {
            result = "positive";
        }
        return result;
    }

    public static void main(String[] args) {
        if (!java.util.Objects.equals(name(-1), "negative")) {
            throw new AssertionError(String.valueOf(name(-1)));
        }
        if (!java.util.Objects.equals(name(0), "zero")) {
            throw new AssertionError(String.valueOf(name(0)));
        }
        if (!java.util.Objects.equals(name(3), "positive")) {
            throw new AssertionError(String.valueOf(name(3)));
        }

    }
}
