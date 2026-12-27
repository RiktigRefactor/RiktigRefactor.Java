// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            int k = args.length;
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue((switch (k) { case 0 -> "app.Main$Factory"; default -> "none"; }), (switch (k) { case 0 -> "make"; default -> "none"; })).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
