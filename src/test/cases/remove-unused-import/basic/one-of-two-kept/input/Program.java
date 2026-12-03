import lib.Util;
/*|*/import java.util.List;

public class Program {
    public static void main(String[] args) {
        if (Util.twice(2) != 4) {
            throw new AssertionError("twice");
        }
    }
}
