// ATTACK a rename --new-name create
// ATTACK b rename --new-name provider
// ATTACK c rename --new-name Fast
// MAIN module:mod/app.Main
//// FILE module-info.java
module mod {
    exports app;
    uses app.Service;
    provides app.Service with app.Plugins.Impl, app.Plugins.Other;
}
//// FILE app/Service.java
package app;
public interface Service { String name(); }
//// FILE app/Plugins.java
package app;
public class Plugins {
    public static class /*@c*/Impl implements Service {
        private final String n;
        public Impl() { n = "by constructor"; }
        Impl(String n) { this.n = n; }
        public static Impl /*@a*/provider() { return new Impl("by provider()"); }
        public String name() { return n; }
    }
    public static class Other implements Service {
        private final String n;
        public Other() { n = "Other by constructor"; }
        Other(String n) { this.n = n; }
        public static Other /*@b*/make() { return new Other("Other by make()"); }
        public String name() { return n; }
    }
}
//// FILE app/Main.java
package app;
import java.util.ServiceLoader;
public class Main { public static void main(String[] args) { for (Service s : ServiceLoader.load(Service.class)) System.out.println("service " + s.name()); } }
