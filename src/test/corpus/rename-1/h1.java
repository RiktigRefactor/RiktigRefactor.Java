// ATTACK syn rename --new-name B
// ATTACK val rename --new-name y
// ATTACK when rename --new-name when
// ATTACK rec rename --new-name module
// ATTACK gen rename --new-name Zed
// ATTACK lab rename --new-name out
// ATTACK iface rename --new-name getFirst
// ATTACK pat rename --new-name Pt
// ATTACK dflt rename --new-name length
// ATTACK cap rename --new-name String
// ATTACK close rename --new-name close
// ATTACK iter rename --new-name iterator
// ATTACK enumc rename --new-name GREEN
// ATTACK sw rename --new-name BLUE
// ATTACK compact rename --new-name lo
// ATTACK sealed rename --new-name Circle
// ATTACK tv rename --new-name U
// ATTACK anon rename --new-name size
// ATTACK ref rename --new-name of
// ATTACK priv rename --new-name secret
import java.util.*; import java.util.function.*;
public class Main {
  static class /*@syn*/C { public String toString() { return "nested"; } }
  static Supplier<String> cap() { int /*@val*/x = 3; class L { int val$y = 9; String s() { return "" + x + val$y; } } return new L()::s; }
  static String guard(Object o) { return switch (o) { case Integer /*@when*/i when i > 3 -> "big" + i; default -> "other"; }; }
  int /*@rec*/count = 4;
  interface Shape {} record Pt(int a, int b) implements Shape {} record /*@pat*/Seg(Pt p, Pt q) implements Shape {}
  static String de(Shape s) { return switch (s) { case Seg(Pt(var a, var b), var q) -> "seg" + a + b + q; case Pt(int a, int b) -> "pt" + a; default -> "?"; }; }
  static class MyList extends ArrayList<String> { String /*@iface*/head() { return "head"; } }
  static class CS { int /*@dflt*/len() { return 3; } }
  static class /*@cap*/Str { }
  static class Res implements AutoCloseable { public void close() { System.out.println("closed"); } void /*@close*/finish() { System.out.println("finish"); } }
  static class It { Iterator<String> /*@iter*/items() { return List.of("a").iterator(); } }
  enum Col { /*@enumc*/RED, BLUE; static final int GREEN = 5; }
  static int sw(Col c) { return switch (c) { case /*@sw*/RED -> 1; case BLUE -> 2; }; }
  record Range(int lo, int hi) { Range { int /*@compact*/t = lo; if (t > hi) { lo = hi; hi = t; } } }
  sealed interface Sh permits Sq, Circle {} record /*@sealed*/Sq() implements Sh {} record Circle() implements Sh {}
  static class G<U> { </*@tv*/T> String m(T t, U u) { return "" + t + u; } }
  static int anon() { int /*@anon*/n = 7; return new ArrayList<Integer>() { int f() { return n; } }.f(); }
  static class Ov { static String of(Object o) { return "obj"; } static String /*@ref*/str(String s) { return "str"; } }
  static class P1 { private String /*@priv*/hid() { return "P1"; } String call() { return hid(); } } static class P2 extends P1 { String secret() { return "P2"; } }
  public static void main(String[] a) throws Exception {
    System.out.println(new C() + " " + new Main$B()); System.out.println(cap().get()); System.out.println(guard(5)); System.out.println(new Main().count);
    System.out.println(de(new Seg(new Pt(1, 2), new Pt(3, 4)))); 
    var l = new MyList(); l.add("x"); System.out.println(l.head() + l.getFirst()); System.out.println(new CS().len()); new Str();
    try (var r = new Res()) { r.finish(); } new It().items(); System.out.println(Col.RED.ordinal() + sw(Col.RED) + Col.GREEN);
    System.out.println(new Range(5, 1)); Sh s = new Sq(); System.out.println(s instanceof Sq); System.out.println(new G<Integer>().m("a", 1)); System.out.println(anon());
    Function<String, String> f = Ov::of; System.out.println(f.apply("q") + Ov.str("")); System.out.println(new P2().call());
    /*@lab*/outer: for (int i = 0; i < 3; i++) { out: for (;;) { if (i == 1) break outer; break out; } }
  }
}
class Main$B { public String toString() { return "top"; } }
