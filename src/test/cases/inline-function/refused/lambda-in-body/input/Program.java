import java.util.*;

public class Program {
    static int applyTwice(int n) {
        java.util.function.IntUnaryOperator add = x -> x + n;
        return add.applyAsInt(add.applyAsInt(0));
    }

    public static void main(String[] args) {
        int result = /*|*/applyTwice(3);
        if (result != 6) {
            throw new AssertionError(result);
        }
    }
}
