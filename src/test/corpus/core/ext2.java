// ATTACK k extract-method --new-name ext
// ATTACK k2 extract-iife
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
// ATTACK i extract-method --new-name helper
// ATTACK j extract-method --new-name ext
// ATTACK j2 extract-iife
// ATTACK l extract-method --new-name ext
// ATTACK l2 extract-iife
// ATTACK m extract-method --new-name ext
// ATTACK m2 extract-iife
// ATTACK n extract-method --new-name ext
// ATTACK n2 extract-iife
// ATTACK o extract-method --new-name ext
// ATTACK o2 extract-iife
import java.io.*;
import java.util.*;
import java.util.function.*;
class NumBox<T extends Number> {
    static String show(Number n) { return "show(Number)"; }
    static String show(Object o) { return "show(Object)"; }
    String m(T t) { String r; /*[k*//*[k2*/r = show(t);/*]k2*//*]k*/ return r; }
    <U extends T> String n(U u) { return /*[a*//*[a2*/show(u)/*]a2*//*]a*/; }
    class Inner { String in(T t) { return /*[b*//*[b2*/show(t) + t/*]b2*//*]b*/; } }
}
class Parent { String helper(long x) { return "Parent.helper(long)"; } protected String prot() { return "prot"; } }
class Child extends Parent {
    String use() { return helper(5); }
    String calc(int v) { return /*[i*/"v" + v/*]i*/; }
    String sup() { return /*[j*//*[j2*/super.prot() + prot()/*]j2*//*]j*/; }
    public String prot() { return "Child.prot"; }
}
enum Op {
    ADD { int apply(int a, int b) { return /*[l*//*[l2*/a + b/*]l2*//*]l*/; } },
    MUL { int apply(int a, int b) { return a * b; } };
    abstract int apply(int a, int b);
    int twice(int a) { return /*[m*//*[m2*/apply(a, a) + ordinal()/*]m2*//*]m*/; }
}
record Range(int lo, int hi) {
    Range { /*[n*//*[n2*/if (lo > hi) throw new IllegalArgumentException("bad");/*]n2*//*]n*/ }
    int span() { return /*[o*//*[o2*/hi - lo/*]o2*//*]o*/; }
}
public class Main {
    final int fin;
    int count;
    Main() { /*[c*//*[c2*/count = 5; System.out.println("ctor " + count);/*]c2*//*]c*/ fin = 3; }
    static String read(Reader r) throws IOException { /*[d*//*[d2*/int c = r.read(); if (c < 0) throw new EOFException("eof");/*]d2*//*]d*/ return "read"; }
    static void rethrow() throws IOException { try { read(new StringReader("")); } catch (Exception e) { /*[e*//*[e2*/System.out.println("rethrow"); throw e;/*]e2*//*]e*/ } }
    static int loop() { int sum = 0; for (int i = 0; i < 4; i++) { /*[f*//*[f2*/sum += i; if (i == 2) sum *= 10;/*]f2*//*]f*/ } return sum; }
    static String lam() { int base = 3; Supplier<String> s = () -> { int k = base + 1; return /*[g*//*[g2*/"k" + k * base/*]g2*//*]g*/; }; return s.get(); }
    static int twoResults(int a) { int x = a, y = a; /*[h*//*[h2*/x += 1; y *= 2; if (x > 100) y = 0;/*]h2*//*]h*/ return x * 100 + y; }
    public static void main(String[] args) throws Exception {
        NumBox<Integer> nb = new NumBox<>();
        System.out.println(nb.m(1) + nb.n(2) + nb.new Inner().in(3));
        Child ch = new Child(); System.out.println(ch.use() + ch.calc(1) + ch.sup());
        System.out.println(Op.ADD.apply(2, 3) + " " + Op.MUL.twice(3));
        System.out.println(new Range(1, 4).span());
        new Main();
        try { read(new StringReader("")); } catch (IOException e) { System.out.println(e); }
        try { rethrow(); } catch (IOException e) { System.out.println(e); }
        System.out.println(loop() + lam() + twoResults(4));
    }
}
