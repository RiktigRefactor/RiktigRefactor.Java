import java.util.ArrayList;
import java.util.List;

public class Program {
    static int score(boolean tie) {
        int result = 10;
        /*|*/if (tie) {
            result = 0;
        } else {
            result = result + 5;
        }
        return result;
    }

    public static void main(String[] args) {
        if (!java.util.Objects.equals(score(true), 0)) {
            throw new AssertionError(String.valueOf(score(true)));
        }
        if (!java.util.Objects.equals(score(false), 15)) {
            throw new AssertionError(String.valueOf(score(false)));
        }

    }
}
