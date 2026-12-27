// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    static final String CLS = "app.Main$Factory"; static final String MEM = "make";
    public static void main(String[] args) {
        try {
            
            System.out.println(Factory.class.getMethod(MEM).invoke(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
