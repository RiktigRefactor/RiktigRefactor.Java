/*|*/import java.util.List;
import lib.*;
import java.util.ArrayList;

public class Program {
    public static void main(String[] args) {
        List<String> list = new ArrayList<>();
        if (!list.isEmpty()) {
            throw new AssertionError("empty");
        }
    }
}
