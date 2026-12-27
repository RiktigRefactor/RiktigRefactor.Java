// ATTACK val rename --new-name y
import java.util.function.*;
public class Main {
  static Supplier<String> cap() { int /*@val*/x = 3; class L { int val$y = 9; String s() { return "" + x + val$y; } } return new L()::s; }
  static int go() { return 1; }
  static void m() {}
  public static void main(String[] a) { System.out.println(cap().get()); }
}
