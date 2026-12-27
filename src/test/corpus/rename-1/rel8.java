// ATTACK first rename --new-name getFirst
// ATTACK away rename --new-name top
// ATTACK strip rename --new-name strip
// ATTACK chars rename --new-name chars
// ATTACK rec rename --new-name record
// ATTACK recm rename --new-name record
// ATTACK tot rename --new-name total
// ATTACK anon rename --new-name total
// ATTACK cap rename --new-name total
// ATTACK str rename --new-name description
// ATTACK isEmpty rename --new-name isEmpty
//// FILE pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>a</artifactId><version>1</version>
<properties><maven.compiler.release>8</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties></project>
//// FILE src/main/java/Main.java
import java.util.*;
import java.util.function.*;
public class Main {
  static class L extends ArrayList<String> { private static final long serialVersionUID = 1; public String /*@first*/head() { return "HEAD"; } }
  static class L2 extends ArrayList<String> { private static final long serialVersionUID = 1; public String /*@away*/getLast() { return "LAST"; } }
  static class Cs implements CharSequence { public int length() { return 0; } public char charAt(int i) { return 'c'; } public CharSequence subSequence(int a, int b) { return this; } public String toString() { return ""; } public boolean /*@isEmpty*/none() { return false; } }
  static int /*@rec*/count = 2; static int /*@recm*/calc(int x) { return x + count; }
  static class Base { int total = 5; int /*@tot*/sum = 6; int both() { return total + sum; } }
  static class Sub extends Base { int /*@str*/name = 1; int f() { return total + name; } }
  static int anon(final int /*@anon*/n) { return new Object() { int total = 9; int f() { return total + n; } }.f(); }
  static Supplier<Integer> cap(int /*@cap*/n) { return () -> { int total = 1; return total + n; }; }
  public static void main(String[] a) throws Exception {
    List<String> l = new L(); l.add("x"); List<String> l2 = new L2(); l2.add("y");
    System.out.println(List.class.getMethod("get" + "First".trim().substring(0)).invoke(l)); System.out.println(List.class.getMethod("get" + "Last".trim()).invoke(l2));
    System.out.println(((L) l).head() + ((L2) l2).getLast() + calc(1) + new Base().both() + new Sub().f() + anon(1) + cap(2).get() + new Cs().none() + CharSequence.class.getMethod("is" + "Empty".trim()).invoke(new Cs()));
  }
}
