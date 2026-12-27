// ATTACK c rename --new-name Maker
// LIMITATION c the program puts the name together at run time.
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            String cls = new StringBuilder("app.Main$").append("Factory").toString(); String mem = new StringBuilder("ma").append("ke").toString();
            System.out.println(Class.forName(cls).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
