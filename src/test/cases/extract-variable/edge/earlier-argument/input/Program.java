public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();
    static int a() { trace.add("a"); return 1; }
    static int b() { trace.add("b"); return 2; }
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int sum(int x, int y) { return x + y; }

    public static void main(String[] args) {
        int v = sum(a(), /*[*/b()/*]*/);
        check(v == 3 && trace.equals(java.util.List.of("a", "b")), trace);
    }
}
