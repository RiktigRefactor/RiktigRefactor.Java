public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();
    static int a() { trace.add("a"); return 1; }
    static int b() { trace.add("b"); return 2; }
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static Program make() { trace.add("make"); return new Program(); }
    int use(int x) { trace.add("use"); return x; }

    public static void main(String[] args) {
        int v = make().use(/*[*/b()/*]*/);
        check(v == 2 && trace.equals(java.util.List.of("make", "b", "use")), trace);
    }
}
