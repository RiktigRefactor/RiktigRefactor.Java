import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        char letter = 'a';
        String text = "" + extracted(letter);
        if (!text.equals("A")) {
            throw new AssertionError(text);
        }
    }

    private static char extracted(char letter) {
        return Character.toUpperCase(letter);
    }
}
