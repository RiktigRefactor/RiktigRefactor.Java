// ATTACK a move-static-member --target Target
// ATTACK b move-static-member --target Target
// ATTACK c move-static-member --target Target
// ATTACK d move-static-member --target Target
// ATTACK e move-static-member --target Target
// ATTACK f move-static-member --target Target
// ATTACK g move-static-member --target Target
// ATTACK h move-static-member --target Quiet
// ATTACK i move-static-member --target Quiet
// ATTACK j move-static-member --target Target
// ATTACK k move-static-member --target Target
// ATTACK l move-static-member --target HasSuper
// ATTACK m move-static-member --target q.Far
// ATTACK l2 move-static-member --target Target2
// ATTACK t move-static-member --target Target
// ATTACK n move-static-member --target Target
// ATTACK o move-static-member --target Quiet
// ATTACK p move-static-member --target Target
// ATTACK r move-static-member --target Quiet
// ATTACK s move-static-member --target Quiet
import java.util.*;
class Log { static List<String> lines = new ArrayList<>(); static int reg(String s) { lines.add(s); return lines.size(); } }
class Noisy { Noisy(String s) { Log.lines.add("new Noisy " + s); } }
class Item { static String name() { return "top Item"; } }
class Source {
    static final int RATE = 3;
    static String /*@a*/plain() { return "plain"; }
    static String /*@b*/usesRate() { return "rate" + RATE; }
    static String /*@c*/usesItem() { return Item.name(); }
    static String /*@d*/fmt(String s) { return "Source.fmt(String)"; }
    static String /*@e*/helperUser() { return helper(); }
    static String helper() { return "Source.helper"; }
    static final int /*@f*/MAX = 10;
    static int /*@g*/counter;
    static String /*@j*/hidden() { return "Source.hidden"; }
    static final Integer /*@k*/BOXED = 5;
    static String /*@n*/list() { List<String> l = new ArrayList<>(); l.add("x"); return l.toString(); }
    static String /*@p*/inherit() { return greet(); }
    static String greet() { return "Source.greet"; }
    static String /*@l*/toSuper() { return "toSuper"; }
    public static String /*@m*/toFar() { return new ArrayList<String>(List.of("a")).toString(); }
    static String /*@l2*/toNoisy() { return "toNoisy"; }
}
class InitSource { static Noisy n = new Noisy("InitSource"); static String /*@h*/quiet() { return "quiet"; } }
class InitSource2 { static int id = Log.reg("InitSource2"); static final int /*@i*/CONST = 4; static String /*@o*/m2() { return "m2"; } }
class LazySource { static final Object LOCK = new Object(); static String /*@r*/lz() { return "lz"; } }
interface Limits { int /*@s*/TOP = 9; }
class TargetParent { static String hidden() { return "TargetParent.hidden"; } static String greet() { return "TargetParent.greet"; } }
class Target extends TargetParent {
    static final int RATE = 99;
    static class Item { static String name() { return "Target.Item"; } }
    static String fmt(Object o) { return "Target.fmt(Object)"; }
    static String helper() { return "Target.helper"; }
    static String existing() { return fmt("x") + hidden(); }
}
class Quiet { }
class Target2 { static Noisy keep = new Noisy("Target2"); }
class Thrower { static int bad = Integer.parseInt("x"); static String /*@t*/safe() { return "safe"; } }
class SuperInit { static { Log.lines.add("SuperInit init"); } }
class HasSuper extends SuperInit { }
public class Main {
    public static void main(String[] args) {
        System.out.println(Source.plain() + Source.usesRate() + Source.usesItem() + Source.fmt("s") + Source.helperUser());
        System.out.println(Log.lines);
        System.out.println(Source.MAX + Source.counter++ + Source.hidden() + Source.BOXED + Source.list() + Source.inherit());
        System.out.println(InitSource.quiet()); System.out.println(Log.lines);
        System.out.println(InitSource2.CONST + InitSource2.m2()); System.out.println(Log.lines);
        System.out.println(LazySource.lz() + Limits.TOP + Source.toSuper() + Source.toFar() + Source.toNoisy());
        try { System.out.println(Thrower.safe()); } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
        System.out.println(Target.existing() + q.Far.far()); System.out.println(Log.lines);
    }
}
//// FILE q/Far.java
package q;
import java.awt.List;
public class Far { public static String far() { return "far"; } }
