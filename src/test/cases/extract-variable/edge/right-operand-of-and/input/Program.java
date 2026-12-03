public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();
    static int a() { trace.add("a"); return 1; }
    static int b() { trace.add("b"); return 2; }
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static boolean expensive() { trace.add("expensive"); return true; }

    public static void main(String[] args) {
        boolean enabled = false;
        boolean v = enabled && /*[*/expensive()/*]*/;
        check(!v && trace.isEmpty(), trace);
    }
}
