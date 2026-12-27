// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            boolean yes = args.length == 0;
            System.out.println(Factory.class.getMethod((yes ? "make" : "none")).invoke(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
