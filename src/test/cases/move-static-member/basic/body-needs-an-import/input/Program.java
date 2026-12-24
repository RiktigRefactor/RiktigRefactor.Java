package app;

import java.util.ArrayList;
import java.util.List;

public class Program {
    static List<String> /*|*/names() {
        return new ArrayList<>(List.of("a"));
    }

    public static void main(String[] args) {
        if (names().size() != 1) {
            throw new AssertionError();
        }
    }
}
