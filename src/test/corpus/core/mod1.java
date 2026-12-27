// ATTACK a rename --new-name Fast
// ATTACK b rename --new-name Shown
// ATTACK c move-static-member --target hidden.Secret
// ATTACK d move-static-member --target app.Main
// ATTACK e rename --new-name helper2
// MAIN module:mod/app.Main
//// FILE module-info.java
module mod {
    exports app;
    uses app.Service;
    provides app.Service with app.Plugins.Impl;
    opens app to java.base;
}
//// FILE app/Service.java
package app;
public interface Service { String name(); }
//// FILE app/Plugins.java
package app;
public class Plugins {
    public static class /*@a*/Impl implements Service { public String name() { return "Impl"; } }
    static class /*@b*/Shy { public String toString() { return "shy"; } }
    public static String /*@c*/util() { return "util"; }
}
//// FILE hidden/Secret.java
package hidden;
public class Secret { public static String /*@d*/secret() { return "secret"; } public static String /*@e*/helper() { return "helper"; } }
//// FILE app/Main.java
package app;
import java.util.ServiceLoader;
public class Main {
    public static void main(String[] args) throws Exception {
        for (Service s : ServiceLoader.load(Service.class)) System.out.println("service " + s.name());
        System.out.println(new Plugins.Shy() + Plugins.util() + hidden.Secret.secret() + hidden.Secret.helper());
    }
}
