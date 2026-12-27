// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            int k = args.length;
            System.out.println(Factory.class.getMethod((switch (k) { case 0 -> "make"; default -> "none"; })).invoke(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
