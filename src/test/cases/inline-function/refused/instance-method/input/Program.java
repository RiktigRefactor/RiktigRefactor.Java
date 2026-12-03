import java.util.*;

public class Program {
    int base = 5;

    int plusBase(int n) {
        return n + base;
    }

    public static void main(String[] args) {
        Program program = new Program();
        int result = program./*|*/plusBase(1);
        if (result != 6) {
            throw new AssertionError(result);
        }
    }
}
