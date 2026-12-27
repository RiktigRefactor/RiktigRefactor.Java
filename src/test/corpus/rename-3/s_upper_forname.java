// ATTACK c rename --new-name Maker
// LIMITATION c the program puts the name together at run time.
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            
            System.out.println(Class.forName("app.Main$" + "FACTORY".charAt(0) + "actory").getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
