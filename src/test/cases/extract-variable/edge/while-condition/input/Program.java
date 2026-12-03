public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();
    static int a() { trace.add("a"); return 1; }
    static int b() { trace.add("b"); return 2; }
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int calls = 0;
    static int limit() { calls++; return 3; }

    public static void main(String[] args) {
        int i = 0;
        while (i < /*[*/limit()/*]*/) {
            i++;
        }
        check(i == 3 && calls == 4, calls);
    }
}
