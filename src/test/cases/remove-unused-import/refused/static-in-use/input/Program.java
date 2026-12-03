/*|*/import static lib.Util.twice;

public class Program {
    public static void main(String[] args) {
        if (twice(2) != 4) {
            throw new AssertionError("twice");
        }
    }
}
