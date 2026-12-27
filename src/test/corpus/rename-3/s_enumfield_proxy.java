// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    enum Kind { FACTORY("app.Main$Factory", "make"); final String cls, mem; Kind(String c, String m) { cls = c; mem = m; } }
    public static void main(String[] args) {
        try {
            
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue(Kind.FACTORY.cls, Kind.FACTORY.mem).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
