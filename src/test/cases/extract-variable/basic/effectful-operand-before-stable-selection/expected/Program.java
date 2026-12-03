public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();
    static int a() { trace.add("a"); return 1; }
    static int b() { trace.add("b"); return 2; }
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    public static void main(String[] args) {
        int n = 5;
        int second = n;
        int v = a() + second;
        check(v == 6 && trace.equals(java.util.List.of("a")), trace);
    }
}
