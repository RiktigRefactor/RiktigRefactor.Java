// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            java.util.Map<String, String> names = java.util.Map.of("c", "app.Main$Factory", "m", "make");
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue(names.get("c"), names.get("m")).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
