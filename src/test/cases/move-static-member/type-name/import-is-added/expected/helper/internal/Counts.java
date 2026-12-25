package helper.internal;

import helper.Check;

public class Counts {
    public static void counted(int times) {
        Check.calls += times;
    }
}
