// ATTACK a rename --new-name Round
// ATTACK b rename --new-name CRIMSON
// ATTACK c rename --new-name biggest
// ATTACK d rename --new-name put
// ATTACK e rename --new-name begin
// ATTACK f rename --new-name area
// ATTACK g rename --new-name apply
// ATTACK h rename --new-name of
// ATTACK i rename --new-name r
// ATTACK j rename --new-name Shape
// LIMITATION a a record's toString() shows its name.
// MAIN app.Main
//// FILE app/Base.java
package app;
public class Base { protected static int biggest(int a, int b) { return -1; } }
//// FILE app/Main.java
package app;
import static java.lang.Math.max;
import java.util.function.*;
sealed interface Shape permits Circle, Square { double area(); }
record /*@a*/Circle(double r) implements Shape { public double area() { return r * r * 3; } Circle { if (r < 0) throw new IllegalArgumentException(); } static Circle /*@h*/unit() { return new Circle(1); } }
record Square(double s) implements Shape { public double area() { return s * s; } double /*@f*/side() { return s; } }
enum Color { /*@b*/RED { String nick() { return "r"; } }, BLUE; String nick() { return "?"; } }
interface Store<T> { String put(T t); }
abstract class Mem<T> { public String /*@d*/keep(T t) { return "Mem.keep"; } }
class StrMem extends Mem<String> implements Store<String> { public String put(String s) { return "StrMem.put"; } }
class Cmd { String /*@e*/start() { return "started"; } String run(String c) { return switch (c) { case "start" -> start(); case "begin" -> "begin literal"; default -> "?"; }; } }
class Fn { static String /*@g*/twice(Function<String, String> f) { return f.apply("f"); } static String apply(Supplier<String> s) { return s.get(); } }
public class Main extends Base {
    static int /*@c*/most(int a, int b) { return a > b ? a : b; }
    static double sum(Shape sh) { return switch (sh) { case Circle(double /*@i*/rad) -> rad; case Square sq -> sq.side(); }; }
    static class /*@j*/Figure { }
    public static void main(String[] args) {
        Shape sh = new Circle(2); System.out.println(sh + " " + sum(sh) + sum(new Square(3)) + Circle.unit().area());
        System.out.println(Color.RED.nick() + Color.BLUE.nick() + Color.RED.ordinal());
        System.out.println(max(1, 2) + most(3, 4) + biggest(5, 6));
        Store<String> st = new StrMem(); System.out.println(st.put("x") + new StrMem().keep("y"));
        System.out.println(new Cmd().run("start") + new Cmd().run("begin"));
        System.out.println(Fn.twice(x -> x + "!") + Fn.apply(() -> "s") + new Figure().getClass().isMemberClass());
    }
}
