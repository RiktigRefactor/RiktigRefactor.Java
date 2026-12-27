// ATTACK a rename --new-name getX
// ATTACK b rename --new-name label
// ATTACK c rename --new-name count
// ATTACK d rename --new-name x
// ATTACK e rename --new-name code
// ATTACK f rename --new-name m
// ATTACK g rename --new-name run
// ATTACK h rename --new-name nick
// ATTACK i rename --new-name outerHelper
// ATTACK j rename --new-name Util
// ATTACK k rename --new-name p
// ATTACK l rename --new-name n
// ATTACK m rename --new-name tally
// ATTACK n rename --new-name v
// ATTACK o rename --new-name length
// ATTACK q rename --new-name compareTo
// ATTACK r rename --new-name ordinal
// ATTACK s rename --new-name get
// MAIN app.Main
//// FILE p/Target.java
package p;
public class Target { public static String plain() { return "p.Target.plain"; } }
//// FILE app/Main.java
package app;
import java.util.*;
import java.util.function.*;
interface HasX { default int /*@a*/x() { return -1; } }
record Pt(int x) implements HasX { public int /*@d*/doubled() { return x * 2; } }
interface Named { default String /*@b*/name() { return "Named.default"; } }
enum Color implements Named { RED, BLUE }
interface Sized { default int /*@c*/size() { return -1; } }
class MyList extends ArrayList<String> implements Sized { }
interface Coded { default int /*@e*/hashCode2() { return 7; } default int code() { return 8; } }
class A<T> { String m(T t) { return "A.m"; } String call(T t) { return m(t); } }
@SuppressWarnings({"rawtypes", "unchecked"}) class Raw extends A { String /*@f*/x(Object o) { return "Raw.x"; } }
interface Priv { private String /*@g*/aux() { return "Priv.aux"; } default String go() { return aux(); } }
class PrivImpl implements Priv { public String run() { return "PrivImpl.run"; } }
enum Level { LOW { String /*@h*/only() { return "LOW.only"; } String show() { return only() + nick(); } }, HIGH; String nick() { return "Level.nick"; } String show() { return nick(); } }
class Helper { String help() { return "Helper.help instance"; } }
class Util { static String help() { return "Util.help static"; } }
class Cfg { public Holder Target = new Holder(); }
class Holder { public String plain() { return "Holder.plain instance"; } }
class Ord implements Comparable<Ord> { public int compareTo(Ord o) { return 0; } int /*@q*/cmp(Ord o) { return 5; } }
enum Rank { ONE, TWO; int /*@r*/pos() { return 40; } }
class Lazy2 implements Supplier<String> { public String get() { return "sup"; } public String /*@s*/fetch() { return "fetch"; } }
public class Main {
    static String outerHelper(int v) { return "outerHelper" + v; }
    int n = 3;
    static String anon() { return new Object() { String /*@i*/mine(int v) { return "mine" + v; } String both() { return mine(1) + outerHelper(2); } }.both(); }
    static String obscure() { Helper /*@j*/h = new Helper(); return h.help() + Util.help(); }
    static String pkg(Cfg /*@k*/cfg) { return cfg.Target.plain() + p.Target.plain(); }
    String pat(Object o) { return o instanceof String /*@l*/s && s.length() > n ? "long" : "short"; }
    static int tally = 100;
    static String rec(Object o) { return switch (o) { case Pt(int /*@m*/v) when v > tally -> "big"; case Pt(int w) -> "pt" + w; default -> "?"; }; }
    static String lam() { int v = 5; IntFunction<String> f = /*@n*/q -> "q" + q + v; return f.apply(1); }
    static String arr(String[] xs) { int /*@o*/len = 9; return xs.length + "/" + len; }
    public static void main(String[] args) {
        HasX hx = new Pt(4); System.out.println(hx.x() + " " + new Pt(4).doubled() + " " + (hx instanceof Pt(int v) ? v : 0));
        Named nm = Color.RED; System.out.println(nm.name());
        Sized sz = new MyList(); System.out.println(sz.size());
        System.out.println(new Coded() { }.hashCode2() + new Raw().call("x") + new Raw().x(1) + new PrivImpl().go() + new PrivImpl().run());
        System.out.println(Level.LOW.show() + Level.HIGH.show() + anon() + obscure() + pkg(new Cfg()) + new Main().pat("abcd") + rec(new Pt(200)) + lam() + arr(args));
        List<Ord> os = new ArrayList<>(List.of(new Ord(), new Ord())); Collections.sort(os); System.out.println(os.get(0).cmp(null) + Rank.TWO.pos() + Rank.TWO.ordinal() + new Lazy2().fetch());
    }
}
