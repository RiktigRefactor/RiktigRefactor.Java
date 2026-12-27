// ATTACK c rename --new-name Maker
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            java.util.function.Supplier<String> c = () -> "app.Main$Factory"; java.util.function.Supplier<String> m = () -> "make";
            System.out.println(Class.forName(c.get()).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
