// ATTACK a rename --new-name CRIMSON
// ATTACK b rename --new-name BLUE
// ATTACK c rename --new-name nick
// ATTACK d rename --new-name LOW
// ATTACK e rename --new-name helper
// ATTACK f rename --new-name SCARLET
// ATTACK g rename --new-name Shade
// ATTACK h rename --new-name label
// ATTACK i rename --new-name RUBY
// ATTACK j rename --new-name VALUE
// MAIN app.Main
//// FILE app/Main.java
package app;
import static app.Color.RED;
enum Color {
    /*@a*/RED("r") { String nick() { return "red!" + helper(); } String /*@c*/only() { return "only"; } },
    /*@b*/GREEN("g") { String nick() { return "green" + RED.code; } },
    BLUE("b");
    final String code;
    Color(String code) { this.code = code; }
    String nick() { return "?" + code; }
    String /*@h*/helper() { return "h"; }
    static final Color DEFAULT = RED;
}
enum Level { /*@d*/HIGH { int w() { return 9; } }, LOW; int w() { return 1; } static int /*@e*/top() { return HIGH.w(); } }
enum Op implements java.util.function.IntBinaryOperator {
    /*@f*/ADD { public int applyAsInt(int a, int b) { return a + b; } }, MUL { public int applyAsInt(int a, int b) { return a * b; } };
}
enum /*@g*/Tone { /*@i*/DARK { String s() { return "dark"; } }; String s() { return "tone"; } static final String /*@j*/NAME = "n"; }
public class Main {
    public static void main(String[] args) {
        Color c = RED;
        String s = switch (c) { case RED -> "is red"; case GREEN -> "is green"; default -> "other"; };
        System.out.println(s + c.nick() + Color.GREEN.nick() + Color.BLUE.nick() + Color.DEFAULT.ordinal() + c.getClass().getSuperclass().getSimpleName().length());
        System.out.println(Level.top() + Level.HIGH.w() + Level.LOW.w() + Op.ADD.applyAsInt(2, 3) + Op.MUL.applyAsInt(2, 3) + Tone.DARK.s() + Tone.NAME + (Tone.DARK.compareTo(Tone.DARK)));
        java.util.EnumMap<Color, String> m = new java.util.EnumMap<>(Color.class); m.put(RED, "x"); System.out.println(m.get(Color.RED) + m.size());
    }
}
