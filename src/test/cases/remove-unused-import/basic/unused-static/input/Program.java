import java.util.ArrayList;
/*|*/import static lib.Util.twice;

public class Program {
    public static void main(String[] args) {
        if (new ArrayList<String>().size() != 0) {
            throw new AssertionError("size");
        }
    }
}
