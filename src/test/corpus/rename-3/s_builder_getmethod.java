// ATTACK m rename --new-name build
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            String cls = new StringBuilder("app.Main$").append("Factory").toString(); String mem = new StringBuilder("ma").append("ke").toString();
            System.out.println(Factory.class.getMethod(mem).invoke(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
