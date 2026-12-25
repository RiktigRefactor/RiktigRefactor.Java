package helper.internal;

public class Counts {
    public static void counted(int times) {
        helper.Check.calls += times;
    }
}
