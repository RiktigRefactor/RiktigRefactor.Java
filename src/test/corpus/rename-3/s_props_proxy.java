// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            java.util.Properties pr = new java.util.Properties(); pr.setProperty("c", "app.Main$Factory"); pr.setProperty("m", "make");
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue(pr.getProperty("c"), pr.getProperty("m")).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
