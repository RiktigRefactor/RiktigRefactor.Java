package app;

import helper.Check;
import helper.internal.Counts;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        Counts.counted(2);
        if (List.of().size() == 1) return;
        if (Check.calls() != 2) {
            throw new AssertionError();
        }
    }
}
