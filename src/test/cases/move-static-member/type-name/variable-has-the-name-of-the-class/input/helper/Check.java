package helper;

public class Check {
    public static int calls;

    public static void /*|*/counted(int times) {
        calls += times;
    }

    public static int calls() {
        return calls;
    }
}
