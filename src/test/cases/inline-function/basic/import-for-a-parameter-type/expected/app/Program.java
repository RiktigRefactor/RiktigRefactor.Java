package app;

import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<String> texts = helper.Sizes.names();
        int count = texts.size();
        int result = count + 1;
        if (result != 2) {
            throw new AssertionError(result);
        }
    }
}
