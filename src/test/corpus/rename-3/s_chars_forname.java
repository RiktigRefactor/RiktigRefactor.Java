// ATTACK c rename --new-name Maker
// LIMITATION c the program puts the name together at run time.
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            
            System.out.println(Class.forName(new String(new char[] {'a','p','p','.','M','a','i','n','$','F','a','c','t','o','r','y'})).getDeclaredConstructor().newInstance());
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
