public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static String /*|*/join(String a, int middle, String b) {
        return a + middle + b;
    }

    public static void main(String[] args) {
        int m = 5;
        check(join("x", m, "y").equals("x5y"), "join");
    }
}
