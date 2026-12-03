import java.util.ArrayList;
/*|*/import lib.Util;

public class Program {
    public static void main(String[] args) {
        if (new ArrayList<String>().size() != 0) {
            throw new AssertionError("size");
        }
    }
}
