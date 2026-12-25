package app;

import helper.Check;

public class Program {
    public static void main(String[] args) {
        String Counts = "";
        helper.internal.Counts.counted(2 + Counts.length());
        int unused = 1;
        if (Check.calls() != 2) {
            throw new AssertionError();
        }
    }
}
