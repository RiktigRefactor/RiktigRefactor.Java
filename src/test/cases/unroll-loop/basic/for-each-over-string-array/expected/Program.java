import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        StringBuilder text = new StringBuilder();
        {
            String word = "a";
            text.append(word).append('-');
        }
        {
            String word = "b";
            text.append(word).append('-');
        }
        {
            String word = "c";
            text.append(word).append('-');
        }
        if (!(text.toString().equals("a-b-c-"))) {
            throw new AssertionError(text);
        }
    }
}
