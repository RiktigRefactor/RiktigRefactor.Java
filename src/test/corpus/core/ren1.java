// ATTACK a rename --new-name run
// ATTACK b rename --new-name put
// ATTACK d rename --new-name who
// ATTACK e rename --new-name sel
// ATTACK f rename --new-name sel2
// ATTACK g rename --new-name total
// ATTACK h rename --new-name size
// ATTACK i rename --new-name x
// ATTACK j rename --new-name total
// ATTACK l rename --new-name Item
// ATTACK q rename --new-name toString
// ATTACK y rename --new-name doubled
// ATTACK z rename --new-name run
// ATTACK ac rename --new-name exec
// ATTACK ad rename --new-name exec
// ATTACK ae rename --new-name hashCode
// ATTACK af rename --new-name length
import java.util.function.*;
interface Job { default String run() { return "Job.default"; } }
class Base { public String /*@a*/go() { return "Base.go"; } }
class Worker extends Base implements Job { }
interface Sink<T> { default String put(T t) { return "Sink.default"; } }
class Box<T> { public String /*@b*/add(T t) { return "Box.add"; } }
class IntBox extends Box<Integer> implements Sink<Integer> { }
class Par { static String who() { return "Par"; } }
class Kid extends Par { static String /*@d*/me() { return "Kid"; } }
class A { int total = 1; }
class B extends A { int /*@g*/count = 2; int get() { return total * 10 + count; } }
class Sup { int total = 7; }
class Item { static String name() { return "Item"; } }
class Holder</*@l*/T> { String make(T t) { return Item.name() + t; } }
interface Named { String /*@q*/label(); }
class Tag implements Named { public String label() { return "tag"; } }
record Pt(int x) { public int /*@y*/x() { return x * 2; } }
interface I1 { default String run() { return "I1.default"; } }
interface I2 { default String /*@z*/go() { return "I2.default"; } }
class Both implements I1, I2 { public String run() { return "Both.run"; } }
interface Task { String /*@ac*/perform(); }
class TaskBase { public String /*@ad*/perform() { return "TaskBase.perform"; } }
class RealTask extends TaskBase implements Task { }
class Sized { int /*@ae*/code() { return 5; } int /*@af*/len() { return 3; } }
public class Main {
    static String /*@e*/pick(long x) { return "pick(long)"; }
    static String sel(int... xs) { return "sel(int...)"; }
    static String /*@f*/other(long x) { return "other(long)"; }
    static String sel2(Integer x) { return "sel2(Integer)"; }
    int size = 5;
    int /*@i*/base = 100;
    int count = 3;
    int m() { int /*@h*/n = 1; return size + n; }
    int lam() { IntUnaryOperator f = x -> x + base; return f.applyAsInt(1); }
    int anon() { return new Sup() { int get() { return /*@j*/count + total; } }.get(); }
    public static void main(String[] args) {
        System.out.println(((Job) new Worker()).run() + " " + new Worker().go());
        System.out.println(((Sink<Integer>) new IntBox()).put(1) + " " + new IntBox().add(1));
        System.out.println(Kid.who() + Kid.me());
        System.out.println(sel(1) + pick(1) + sel2(1) + other(1));
        System.out.println(new B().get());
        Main mm = new Main();
        System.out.println(mm.m() + " " + mm.lam() + " " + mm.anon());
        System.out.println(new Holder<String>().make("x"));
        Named nm = new Tag(); System.out.println(nm.label() + nm);
        Object o = new Pt(4);
        if (o instanceof Pt(int v)) System.out.println("pattern " + v + " " + ((Pt) o).x());
        Both both = new Both(); System.out.println(((I2) both).go() + ((I1) both).run());
        Task t = new RealTask(); System.out.println(t.perform() + new RealTask().perform());
        java.util.Set<Sized> set = new java.util.HashSet<>(); Sized sz = new Sized(); set.add(sz); System.out.println(set.contains(sz) + " " + sz.code() + sz.len());
    }
}
