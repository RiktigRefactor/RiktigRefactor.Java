public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static String join(Pair pair, int middle) {
        String a = pair.a();
        String b = pair.b();
        return a + middle + b;
    }

    record Pair(String a, String b) {}

    public static void main(String[] args) {
        int m = 5;
        check(join(new Pair("x", "y"), m).equals("x5y"), "join");
    }
}
