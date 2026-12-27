// ATTACK c rename --new-name Maker
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            java.util.List<String> names = java.util.List.of("app.Main$Factory", "make");
            System.out.println(Class.forName(names.get(0)).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
