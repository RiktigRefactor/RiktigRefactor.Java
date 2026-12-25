package app;

import helper.Check;

public class Program {
    public static void main(String[] args) {
        helper.internal.Counts.counted(2);
        if (new Counts().size() != 3) throw new AssertionError();
        if (Check.calls() != 2) {
            throw new AssertionError();
        }
    }
}
