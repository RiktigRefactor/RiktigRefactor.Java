package helper;

import java.util.List;

public class Sizes {
    public static List<String> names() {
        return List.of("a");
    }

    public static int size(List<String> texts) {
        int count = texts.size();
        return count;
    }
}
