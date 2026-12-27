// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            java.util.function.Supplier<String> c = () -> "app.Main$Factory"; java.util.function.Supplier<String> m = () -> "make";
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue(c.get(), m.get()).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
