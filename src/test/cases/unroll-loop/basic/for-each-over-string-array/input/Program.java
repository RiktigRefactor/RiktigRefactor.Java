import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        StringBuilder text = new StringBuilder();
        /*|*/for (String word : new String[] {"a", "b", "c"}) {
            text.append(word).append('-');
        }
        if (!(text.toString().equals("a-b-c-"))) {
            throw new AssertionError(text);
        }
    }
}
