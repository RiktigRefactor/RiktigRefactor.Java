public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/add(@Deprecated int a, int b) {
        return a + b;
    }

    public static void main(String[] args) {
        check(add(1, 2) == 3, "add");
    }
}
