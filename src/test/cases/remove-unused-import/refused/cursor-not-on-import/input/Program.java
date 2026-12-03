import lib.Util;

public class Program {
    public static void main(String[] args) {
        /*|*/int unused = 0;
        if (Util.twice(2) != 4) {
            throw new AssertionError("twice");
        }
    }
}
