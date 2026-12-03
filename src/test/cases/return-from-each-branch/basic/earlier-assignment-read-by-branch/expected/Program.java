import java.util.ArrayList;
import java.util.List;

public class Program {
    static int score(boolean tie) {
        int result = 10;
        if (tie) {
            return 0;
        } else {
            return result + 5;
        }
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
