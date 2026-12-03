import java.util.*;

public class Program {
    public static void main(String[] args) {
        int result = Math./*|*/abs(-3);
        if (result != 3) {
            throw new AssertionError(result);
        }
    }
}
