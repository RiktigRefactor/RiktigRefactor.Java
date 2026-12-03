public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/add(int a, int b) {
        int point = 1;
        return a + b + point;
    }

    public static void main(String[] args) {
        check(add(1, 2) == 4, "add");
    }
}
