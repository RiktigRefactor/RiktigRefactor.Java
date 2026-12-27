// ATTACK a rename --new-name copy
// ATTACK b rename --new-name make
// ATTACK c rename --new-name get
// ATTACK d rename --new-name build
// ATTACK e rename --new-name self
// ATTACK f rename --new-name produce
// ATTACK g rename --new-name value
// ATTACK h rename --new-name create
// ATTACK i rename --new-name apply
// ATTACK j rename --new-name convert
// MAIN app.Main
//// FILE app/Main.java
package app;
import java.util.function.*;
class Animal { Animal /*@a*/dup() { return new Animal(); } public String toString() { return "animal"; } }
class Dog extends Animal { @Override Dog dup() { return new Dog(); } Dog /*@b*/copy() { return new Dog(); } public String toString() { return "dog"; } }
interface Source<T> { T /*@c*/next(); }
class Words implements Source<String> { public String next() { return "word"; } public String /*@d*/get() { return "get"; } }
abstract class Builder<B extends Builder<B>> { abstract B /*@e*/me(); B with() { return me(); } }
class CarBuilder extends Builder<CarBuilder> { CarBuilder me() { return this; } CarBuilder self() { return null; } }
interface Maker { Object /*@f*/create(); }
interface StrMaker extends Maker { String create(); default Object produce() { return "produce"; } }
class Impl implements StrMaker { public String create() { return "impl"; } }
class Box<T> { T v; Box(T v) { this.v = v; } T /*@g*/get() { return v; } }
class IntBox extends Box<Integer> { IntBox() { super(1); } Integer get() { return 2; } Integer value() { return 3; } }
class Gen<T extends Number> { String /*@h*/make(T t) { return "Gen.make"; } }
class GenInt extends Gen<Integer> { String make(Integer t) { return "GenInt.make"; } String create(Number n) { return "GenInt.create(Number)"; } }
class Conv implements Function<String, Integer> { public Integer apply(String s) { return s.length(); } public Integer /*@i*/len(Object o) { return -1; } public Object /*@j*/apply2(String s) { return "o"; } Object convert(Object o) { return "c"; } }
public class Main {
    public static void main(String[] args) {
        Animal a = new Dog(); System.out.println(a.dup() + " " + new Dog().copy());
        Source<String> s = new Words(); System.out.println(s.next() + new Words().get());
        System.out.println((new CarBuilder().with() != null) + " " + new CarBuilder().self());
        Maker m = new Impl(); System.out.println(m.create() + " " + ((StrMaker) m).produce());
        Box<Integer> b = new IntBox(); System.out.println(b.get() + new IntBox().value());
        Gen<Integer> g = new GenInt(); System.out.println(g.make(1) + new GenInt().create(1));
        Conv cv = new Conv(); Function<String, Integer> f = cv; System.out.println("" + f.apply("abc") + cv.len("x") + cv.apply2("s") + cv.convert("q"));
    }
}
