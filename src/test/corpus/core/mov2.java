// ATTACK a move-static-member --target p.Target
// ATTACK b move-static-member --target p.Target
// ATTACK c move-static-member --target p.Target
// ATTACK d move-static-member --target p.Target
// ATTACK e move-static-member --target p.Target
// ATTACK f move-static-member --target p.Target
// ATTACK g move-static-member --target p.Rec
// ATTACK h move-static-member --target p.Target.Deep
// ATTACK i move-static-member --target p.Box
// ATTACK j move-static-member --target p.Box
// ATTACK k move-static-member --target p.Target
// ATTACK l move-static-member --target p.Target
// ATTACK m move-static-member --target p.Sub
// ATTACK n move-static-member --target p.Target
// MAIN app.Main
//// FILE p/Source.java
package p;
import java.util.function.*;
public class Source {
    public static final int /*@a*/LIMIT = 3;
    public static final String /*@b*/KEY = "k";
    public static int /*@c*/twice(int x) { return x * 2; }
    public static <T> T /*@d*/id(T t) { return t; }
    /** See {@link #twice(int)}. */
    public static String /*@e*/plain() { return "plain"; }
    private static class Priv { static String v() { return "priv"; } }
    public static String /*@f*/usesPriv() { return Priv.v(); }
    public static String /*@g*/toRec() { return "toRec"; }
    public static String /*@h*/toDeep() { return "toDeep"; }
    public static <T> String /*@i*/generic(T t) { return "generic" + t; }
    public static String /*@j*/usesT() { return T.name(); }
    public static String /*@k*/chain() { return plain() + twice(1) + LIMIT; }
    public static String /*@l*/sameSig(int x) { return "Source.sameSig"; }
    public static String /*@m*/toSub() { return "toSub"; }
    public static String /*@n*/viaObscured() { return "viaObscured"; }
    public static Source make() { System.out.println("make"); return new Source(); }
}
class T { static String name() { return "class T"; } }
//// FILE p/Sub.java
package p;
public class Sub extends Source { }
//// FILE p/Target.java
package p;
public class Target {
    public static class Deep { }
    public String sameSig(int x) { return "Target.sameSig instance"; }
    public static int inTarget() { int LIMIT = 100; return Source.LIMIT + LIMIT; }
    public String plain() { return "Target.plain instance"; }
}
//// FILE p/Rec.java
package p;
public record Rec(int v) { }
//// FILE p/Box.java
package p;
public class Box<T> { }
//// FILE app/Target.java
package app;
class Target { static String plain() { return "app.Target.plain"; } }
//// FILE app/Main.java
package app;
import static p.Source.twice;
import static p.Source.*;
import p.Source;
import p.Sub;
import java.util.function.*;
@interface Max { int value(); }
public class Main {
    @Max(Source.LIMIT) static String sw(String s, int n) {
        String r = switch (s) { case Source.KEY -> "key"; default -> "other"; };
        switch (n) { case LIMIT: return r + "limit"; default: return r; }
    }
    static class Obscure { String viaObscured() { return "Obscure.viaObscured instance"; } }
    public static void main(String[] args) {
        System.out.println(sw("k", 3) + twice(2) + Sub.twice(3) + Source.<String>id("x") + id(1));
        IntUnaryOperator f = Source::twice; Source src = null; System.out.println(f.applyAsInt(4) + src.plain() + Source.make().plain());
        System.out.println(usesPriv() + toRec() + toDeep() + generic(1) + usesT() + chain() + sameSig(1) + Sub.toSub() + p.Target.inTarget());
        Obscure Target = new Obscure(); p.Target p = null;
        System.out.println(viaObscured() + Target.viaObscured() + app.Target.plain());
    }
}
