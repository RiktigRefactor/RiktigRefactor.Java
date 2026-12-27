// ATTACK a rename --new-name writeObject
// ATTACK b rename --new-name serialPersistentFields
// ATTACK c rename --new-name readObjectNoData
// ATTACK d rename --new-name xyz
// ATTACK e rename --new-name m
// ATTACK f rename --new-name GREEN
// ATTACK g rename --new-name hidden
// ATTACK h rename --new-name pick
// ATTACK i rename --new-name max
// ATTACK j rename --new-name Shape
// ATTACK k rename --new-name area
// ATTACK l rename --new-name value
// ATTACK m rename --new-name close
// ATTACK n rename --new-name get
// ATTACK o rename --new-name readObject
// MAIN app.Main
//// FILE a/A.java
package a;
public class A { String m() { return "A.m"; } public String call() { return m(); } }
//// FILE b/B.java
package b;
public class B extends a.A { }
//// FILE a/C.java
package a;
public class C extends b.B { String /*@e*/x() { return "C.x"; } public String cx() { return x(); } }
//// FILE app/Main.java
package app;
import static java.lang.Math.*;
import java.io.*;
import java.util.function.*;
class Data implements Serializable {
    private static final long serialVersionUID = 1L;
    int payload = 7;
    private void /*@a*/save(ObjectOutputStream out) throws IOException { out.defaultWriteObject(); out.writeInt(99); }
    private void /*@o*/load(ObjectInputStream in) throws IOException, ClassNotFoundException { payload = -1; }
    private static final ObjectStreamField[] /*@b*/FIELDS = {};
    private void /*@c*/reset() throws ObjectStreamException { payload = -5; }
}
enum Color { /*@f*/RED { String nick() { return "r"; } }, BLUE; String nick() { return "?"; } }
sealed interface Shape permits Circle, Square { double area(); }
record Circle(double r) implements Shape { public double area() { return r * r * 3; } }
record Square(double s) implements Shape { public double area() { return s * s; } double /*@k*/size() { return s; } }
class /*@j*/Figure { static String kind() { return "figure"; } }
class Res { String /*@m*/shut() { return "shut"; } }
class Sup2 implements Supplier<String> { public String get() { return "sup"; } }
class Lazy extends Sup2 { String /*@n*/fetch() { return "fetch"; } }
@interface Tag { String /*@l*/name() default "t"; }
public class Main {
    static String pick(Object o) { return "pick(Object)"; }
    static String /*@h*/choose(String s) { return "choose(String)"; }
    static int /*@i*/biggest(int a, int b) { return a > b ? a : b; }
    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); new ObjectOutputStream(bo).writeObject(new Data());
        Data back = (Data) new ObjectInputStream(new ByteArrayInputStream(bo.toByteArray())).readObject();
        System.out.println(back.payload + " " + bo.size());
        int abc = 4; int /*@d*/def = abc + 1; System.out.println(def + abc);
        System.out.println(new a.C().call() + new a.C().cx());
        Color c = Color.RED;
        switch (c) { case RED -> System.out.println("red " + c.nick()); case BLUE -> System.out.println("blue"); }
        int /*@g*/outer = 1;
        class Local { int hidden = 50; int get() { return outer + hidden; } }
        System.out.println(new Local().get());
        Function<String, String> f = Main::choose; System.out.println(f.apply("s") + pick("s") + choose("t"));
        System.out.println(max(1, 2) + biggest(3, 4));
        Shape sh = new Square(2); System.out.println(Figure.kind() + switch (sh) { case Circle ci -> ci.area(); case Square sq -> sq.area() + sq.size(); });
        System.out.println(new Res().shut() + new Lazy().fetch() + ((Supplier<String>) new Lazy()).get());
    }
}
