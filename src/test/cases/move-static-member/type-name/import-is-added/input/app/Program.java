package app;

import helper.Check;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        Check.counted(2);
        if (List.of().size() == 1) return;
        if (Check.calls() != 2) {
            throw new AssertionError();
        }
    }
}
