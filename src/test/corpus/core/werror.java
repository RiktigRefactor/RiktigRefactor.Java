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
// ATTACK i rename --new-name apply
// ATTACK j move-static-member --target Tools
// ATTACK k extract-method --new-name ext
// ATTACK k2 extract-iife
// JAVAC -Xlint:all -Werror
import java.util.*;
import java.util.function.*;
class Legacy { @SuppressWarnings("rawtypes") static List raw() { return new ArrayList<>(List.of("a")); } @Deprecated static String old() { return "old"; } }
@Deprecated class OldType { String v = "oldtype"; }
class Tools { static String keep(Supplier<String> s) { return s.get(); } }
public class Main implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    static void a() { @SuppressWarnings("rawtypes") List l = Legacy.raw(); /*[a*//*[a2*/System.out.println(l.size());/*]a2*//*]a*/ }
    @SuppressWarnings({"rawtypes", "unchecked"}) static void b() { List l = Legacy.raw(); /*[b*//*[b2*/l.add("x"); System.out.println(l);/*]b2*//*]b*/ }
    @SafeVarargs static void c(List<String>... ls) { /*[c*//*[c2*/System.out.println(ls.length);/*]c2*//*]c*/ }
    static void d() { @SuppressWarnings("deprecation") OldType o = new OldType(); /*[d*//*[d2*/System.out.println(o.v);/*]d2*//*]d*/ }
    @Deprecated static void e() { /*[e*//*[e2*/System.out.println(Legacy.old());/*]e2*//*]e*/ }
    static <T> void f(Object o) { @SuppressWarnings("unchecked") T t = (T) o; /*[f*//*[f2*/System.out.println(t);/*]f2*//*]f*/ }
    static <T extends Comparable<T>> void g(List<T> xs) { T best = xs.get(0); /*[g*//*[g2*/for (T x : xs) if (x.compareTo(best) > 0) best = x;/*]g2*//*]g*/ System.out.println(best); }
    @SuppressWarnings("unchecked") static <T> void h(Object o) { /*[h*//*[h2*/List<T> l = (List<T>) o; System.out.println(l.size());/*]h2*//*]h*/ }
    static String /*@i*/run(Supplier<String> s) { return s.get(); }
    static String apply(Function<String, String> f) { return f.apply("f"); }
    static String /*@j*/keep(Callable2 c) { return c.call(); }
    interface Callable2 { String call(); }
    int inst = 2;
    void k() { int[] arr = {1, 2}; /*[k*//*[k2*/arr[0] += inst; long big = arr[0]; System.out.println(big + arr[1]);/*]k2*//*]k*/ }
    public static void main(String[] args) {
        a(); b(); c(List.of("a")); d(); f("t"); g(List.of(1, 3, 2)); h(List.of(1)); new Main().k();
        System.out.println(run(() -> "r") + apply(x -> x) + keep(() -> "k"));
        callE();
    }
    @SuppressWarnings("deprecation") static void callE() { e(); }
}
