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
// ATTACK v extract-method --new-name ext
// ATTACK v2 extract-iife
// ATTACK w extract-method --new-name ext
// ATTACK w2 extract-iife
// MAIN app.Main
//// FILE other/Factory.java
package other;
class Hidden { public String toString() { return "hidden"; } }
public class Factory { public static Hidden make() { return new Hidden(); } public static String show(Object o) { return "show(Object)"; } }
//// FILE app/Main.java
package app;
import java.util.*;
import java.util.function.*;
class Outer<T> {
    int total = 10; T held;
    Outer(T t) { held = t; }
    class Inner {
        int own = 1;
        int sum(int v) { return /*[a*//*[a2*/total + own + v/*]a2*//*]a*/; }
        String gen(T t) { return /*[b*//*[b2*/"g" + t/*]b2*//*]b*/; }
    }
    static class Nested { int twice(int v) { return /*[c*//*[c2*/v * 2/*]c2*//*]c*/; } }
    int each(List<Integer> xs) { xs.forEach(x -> /*[d*//*[d2*/total += x/*]d2*//*]d*/); return total; }
    Runnable anon(int n) { return /*[e*//*[e2*/new Runnable() { public void run() { System.out.println("anon " + n + total); } }/*]e2*//*]e*/; }
    int inAnon(int n) { return new Object() { int go() { return /*[f*//*[f2*/n + total/*]f2*//*]f*/; } }.go(); }
    int field = /*[g*//*[g2*/total * 3/*]g2*//*]g*/;
    Supplier<Integer> sup = () -> /*[h*//*[h2*/total + 1/*]h2*//*]h*/;
}
enum Level {
    LOW(1), HIGH(5);
    final int w; int extra;
    Level(int w) { this.w = w; /*[i*//*[i2*/extra = w * 2;/*]i2*//*]i*/ }
}
interface Greeter { default String greet(String n) { return /*[j*//*[j2*/"hi " + n + suffix()/*]j2*//*]j*/; } String suffix(); }
public class Main {
    static int depth(int n) { if (n == 0) return 0; return /*[k*//*[k2*/1 + depth(n - 1)/*]k2*//*]k*/; }
    static void localClass(int base) { /*[l*//*[l2*/class L { int go() { return base + 1; } } System.out.println(new L().go());/*]l2*//*]l*/ }
    static void lambdaReturn(List<Integer> xs) { /*[m*//*[m2*/xs.forEach(x -> { if (x > 1) return; System.out.println("small " + x); });/*]m2*//*]m*/ }
    static void loopVar() { for (int i = 0; i < 5; i++) { /*[n*//*[n2*/if (i == 1) i++;/*]n2*//*]n*/ System.out.print(i); } System.out.println(); }
    static void labeled() { int hits = 0; /*[o*//*[o2*/outer: for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) { if (j == 2) continue outer; if (i == 2) break outer; hits++; }/*]o2*//*]o*/ System.out.println(hits); }
    static void hiddenType() { var r = other.Factory.make(); /*[p*//*[p2*/System.out.println(other.Factory.show(r) + r);/*]p2*//*]p*/ }
    static void narrow() { byte b = 1; String s = ""; /*[q*//*[q2*/b += 300; s += 1; s += 'c';/*]q2*//*]q*/ System.out.println(b + s); }
    static void nullRecv() { String s = null; try { System.out.println(s.concat(/*[r*//*[r2*/side("arg")/*]r2*//*]r*/)); } catch (NullPointerException e) { System.out.println("npe"); } }
    static String side(String x) { System.out.println("side " + x); return x; }
    static <T extends Number> void yieldIn(T t) { /*[s*//*[s2*/String d = switch (t.intValue()) { case 1 -> { String one = "one"; yield one; } default -> "many"; }; System.out.println(d);/*]s2*//*]s*/ }
    static void twr() { /*[t*//*[t2*/try (Scanner sc = new Scanner("12 x")) { System.out.println(sc.nextInt()); }/*]t2*//*]t*/ }
    static void effFinal() { int x; x = 5; int y = /*[u*//*[u2*/x * 2/*]u2*//*]u*/; Runnable r = () -> System.out.println(x + y); r.run(); }
    final List<String> names = new ArrayList<>();
    synchronized void sync(String n) { /*[v*//*[v2*/names.add(n); System.out.println(names.size() + " " + Thread.holdsLock(this));/*]v2*//*]v*/ }
    static void tern(int a) { int c = 0; int r = a > 0 ? /*[w*//*[w2*/side("pos").length()/*]w2*//*]w*/ : side("neg").length() + c; System.out.println(r); }
    public static void main(String[] args) {
        Outer<String> o = new Outer<>("h"); Outer<String>.Inner in = o.new Inner();
        System.out.println(in.sum(2) + in.gen("t") + new Outer.Nested().twice(4) + o.each(List.of(1, 2)));
        o.anon(3).run(); System.out.println(o.inAnon(4) + " " + o.field + " " + o.sup.get());
        System.out.println(Level.HIGH.extra + ((Greeter) () -> "!").greet("bob") + depth(3));
        localClass(4); lambdaReturn(List.of(1, 2)); loopVar(); labeled(); hiddenType(); narrow(); nullRecv(); yieldIn(1); twr(); effFinal(); new Main().sync("n"); tern(1);
    }
}
