// ATTACK c rename --new-name Maker
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    static String cls, mem; static { cls = "app.Main$Factory"; mem = "make"; }
    public static void main(String[] args) {
        try {
            
            System.out.println(Class.forName(cls).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
