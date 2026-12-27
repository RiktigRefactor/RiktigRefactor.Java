// ATTACK c rename --new-name Maker
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            
            System.out.println(Class.forName(java.util.Optional.of("app.Main$Factory").get()).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
