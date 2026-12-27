// ATTACK c rename --new-name Maker
// ATTACK m rename --new-name build
// LIMITATION c the program puts the name together at run time.
// LIMITATION m the program puts the name together at run time.
// MAIN app.Main
//// FILE app/Main.java
package app;
public class Main {
    public static class /*@c*/Factory { public static String /*@m*/make() { return "made"; } public String toString() { return "factory"; } }
    
    public static void main(String[] args) {
        try {
            
            System.out.println(new javax.swing.UIDefaults.ProxyLazyValue(new String(new char[] {'a','p','p','.','M','a','i','n','$','F','a','c','t','o','r','y'}), new String(new char[] {'m','a','k','e'})).createValue(null));
        } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
