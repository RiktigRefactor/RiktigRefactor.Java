// ATTACK c rename --new-name Maker
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) @interface Use { String cls(); String mem(); } @Use(cls = "app.Main$Factory", mem = "make") static class Marked { }
    public static void main(String[] args) {
        try {
            Use u = Marked.class.getAnnotation(Use.class);
            System.out.println(Class.forName(u.cls()).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
