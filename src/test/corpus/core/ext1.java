// ATTACK a extract-method --new-name ext
// ATTACK a2 extract-iife
// ATTACK b extract-method --new-name ext
// ATTACK b2 extract-iife
// ATTACK c extract-method --new-name ext
// ATTACK c2 extract-iife
// ATTACK d extract-method --new-name ext
// ATTACK d2 extract-iife
// ATTACK e extract-method --new-name ext
// ATTACK e2 extract-iife
// ATTACK f extract-method --new-name ext
// ATTACK f2 extract-iife
// ATTACK g extract-method --new-name ext
// ATTACK g2 extract-iife
// ATTACK h extract-method --new-name ext
// ATTACK h2 extract-iife
// ATTACK i extract-method --new-name ext
// ATTACK i2 extract-iife
// ATTACK j extract-method --new-name ext
// ATTACK j2 extract-iife
// ATTACK k extract-method --new-name ext
// ATTACK k2 extract-iife
// ATTACK l extract-method --new-name ext
// ATTACK l2 extract-iife
// ATTACK m extract-method --new-name ext
// ATTACK m2 extract-iife
// ATTACK n extract-method --new-name ext
// ATTACK n2 extract-iife
// ATTACK o extract-method --new-name ext
// ATTACK o2 extract-iife
// ATTACK p extract-method --new-name ext
// ATTACK p2 extract-iife
// ATTACK q extract-method --new-name ext
// ATTACK q2 extract-iife
// ATTACK r extract-method --new-name ext
// ATTACK r2 extract-iife
// ATTACK s extract-method --new-name ext
// ATTACK s2 extract-iife
// ATTACK t extract-method --new-name ext
// ATTACK t2 extract-iife
// ATTACK u extract-method --new-name ext
// ATTACK u2 extract-iife
import java.util.*;
import java.util.function.*;
class NumBox<T extends Number> {
    static String show(Number n) { return "show(Number)"; }
    static String show(Object o) { return "show(Object)"; }
    String m(T t) { /*[k*//*[k2*/String r = show(t);/*]k2*//*]k*/ return r; }
    <U extends Comparable<U>> U max(U a, U b) { return /*[l*//*[l2*/a.compareTo(b) > 0 ? a : b/*]l2*//*]l*/; }
}
public class Main {
    static String pick(Object o) { return "pick(Object)"; }
    static String pick(Comparable<?> c) { return "pick(Comparable)"; }
    static String pick(Integer i) { return "pick(Integer)"; }
    static String pick(long l) { return "pick(long)"; }
    static String pick(int i) { return "pick(int)"; }
    static void risky(boolean b) { if (b) throw new IllegalStateException("boom"); }
    int xArg = 100; String self = "selfField"; int field = 1;
    static void a() { double a = 1e20, b = -1e20, c = 1.0; System.out.println(a + /*[a*//*[a2*/b + c/*]a2*//*]a*/); }
    static void b() { int x = 1, y = 2; System.out.println("s" + /*[b*//*[b2*/x + y/*]b2*//*]b*/); }
    static void c() { int a = 10, b = 4, c = 3; System.out.println(a - /*[c*//*[c2*/b - c/*]c2*//*]c*/); }
    static void d() { int x = 0; try { /*[d*//*[d2*/x = 1; risky(true); x = 2;/*]d2*//*]d*/ } catch (IllegalStateException e) { System.out.println("caught " + x); } }
    static void e() { int x = 0; try { /*[e*//*[e2*/x = 1; risky(true);/*]e2*//*]e*/ } catch (IllegalStateException e) { } finally { System.out.println("finally " + x); } }
    static void f(boolean flag) { var v = flag ? Integer.valueOf(1) : "s"; /*[f*//*[f2*/System.out.println(pick(v));/*]f2*//*]f*/ }
    static void g(boolean flag) { Integer r = /*[g*//*[g2*/flag ? 1 : null/*]g2*//*]g*/; System.out.println(r); }
    static void h(List<? extends Number> l) { var n = /*[h*//*[h2*/l.get(0)/*]h2*//*]h*/; System.out.println(pick(n)); }
    void i() { int x = 1; System.out.println(/*[i*//*[i2*/x + xArg/*]i2*//*]i*/); }
    void j() { System.out.println(/*[j*//*[j2*/self + field/*]j2*//*]j*/); }
    static void m() { final String p = "a"; String s = /*[m*//*[m2*/p + "b"/*]m2*//*]m*/; System.out.println(s == "ab"); }
    static void n() { byte b = 10; short s = 3; var r = /*[n*//*[n2*/b + s/*]n2*//*]n*/; System.out.println(pick(r)); char ch = 'a'; var q = /*[o*//*[o2*/ch/*]o2*//*]o*/; System.out.println(pick(q)); }
    static void p() { int i = 5; long r = /*[p*//*[p2*/i * 1000000/*]p2*//*]p*/ * 1000L; System.out.println(r); Object o = /*[q*//*[q2*/i/*]q2*//*]q*/; System.out.println(pick(o)); }
    static void r(Object o) { if (!(o instanceof String s)) return; /*[r*//*[r2*/System.out.println(s.length());/*]r2*//*]r*/ }
    static void s(Object o) { String d = switch (o) { case Integer i when /*[s*//*[s2*/i > 5/*]s2*//*]s*/ -> "big"; case Integer i -> "small"; default -> "other"; }; System.out.println(d); }
    static void t(String... xs) { /*[t*//*[t2*/System.out.println(xs.length + pick(xs));/*]t2*//*]t*/ }
    static int u(int x) { for (int i = 0; i < 3; i++) { /*[u*//*[u2*/if (i == x) return i * 10; x--;/*]u2*//*]u*/ } return x; }
    public static void main(String[] args) {
        a(); b(); c(); d(); e(); f(true); g(false); h(List.of(1)); new Main().i(); new Main().j();
        System.out.println(new NumBox<Integer>().m(1) + new NumBox<Integer>().max("a", "b"));
        m(); n(); p(); r("abc"); s(7); t("a", "b"); System.out.println(u(2));
    }
}
