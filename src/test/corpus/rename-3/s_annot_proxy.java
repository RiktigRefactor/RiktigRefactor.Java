// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) @interface Use { String cls(); String mem(); } @Use(cls = "app.Main$Factory", mem = "make") static class Marked { }
    public static void main(String[] args) {
        try {
            Use u = Marked.class.getAnnotation(Use.class);
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue(u.cls(), u.mem()).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
