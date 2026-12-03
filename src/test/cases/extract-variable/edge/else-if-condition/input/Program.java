public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();
    static int a() { trace.add("a"); return 1; }
    static int b() { trace.add("b"); return 2; }
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    public static void main(String[] args) {
        int v = 0;
        if (a() > 5) {
            v = 1;
        } else if (/*[*/b()/*]*/ > 1) {
            v = 2;
        }
        check(v == 2 && trace.equals(java.util.List.of("a", "b")), trace);
    }
}
