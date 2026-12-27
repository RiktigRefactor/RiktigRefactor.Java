// ATTACK a rename --new-name core
// ATTACK b rename --new-name modx
// ATTACK c rename --new-name app
// ATTACK d rename --new-name util
// ATTACK e rename --new-name Fast
// ATTACK f rename --new-name java
// ATTACK g rename --new-name Service2
// ATTACK h rename --new-name impl
// MAIN module:mod/app.Main
//// FILE module-info.java
module /*@b*/mod {
    exports app;
    exports app.util to java.base;
    uses app.Service;
    provides app.Service with app.util.Plugins.Impl;
}
//// FILE app/Service.java
package app;
public interface Service { String name(); }
interface /*@g*/Inner2 { }
//// FILE app/util/Plugins.java
package app./*@a*/util;
public class Plugins {
    public static class /*@e*/Impl implements app.Service { public String name() { return "Impl"; } }
    public static String /*@h*/help() { return "help"; }
}
//// FILE app/Main.java
package /*@c*/app;
import java.util.ServiceLoader;
public class Main {
    static class /*@d*/Tools { static String help() { return "Tools.help"; } }
    static String run(String /*@f*/text) { return java.util.List.of(text).get(0) + app.util.Plugins.help() + Tools.help(); }
    public static void main(String[] args) { for (Service s : ServiceLoader.load(Service.class)) System.out.println("service " + s.name()); System.out.println(run("t")); }
}
