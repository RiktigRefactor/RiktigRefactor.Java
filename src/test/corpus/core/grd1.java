// ATTACK a rename --new-name clash
// ATTACK b rename --new-name renamedShared
// ATTACK c extract-method --new-name ext
// ATTACK d move-static-member --target p.Api
// ATTACK e move-static-member --target p.User
// ATTACK f rename --new-name Helper
// MAIN app.Main
//// FILE settings.gradle
rootProject.name = 'g'
include 'core', 'app'
//// FILE core/build.gradle
plugins { id 'java-library' }
//// FILE app/build.gradle
plugins { id 'java' }
dependencies { implementation project(':core') }
//// FILE core/src/main/java/p/Api.java
package p;
public class Api {
    public static String call(int v) { int w = v + 1; return new Helper().assist() + Helper.shared() + /*[c*/w * 3/*]c*/; }
    public static String /*@e*/toApp() { return "toApp"; }
}
//// FILE core/src/main/java/p/Helper.java
package p;
class Helper {
    String /*@a*/assist() { return "core Helper.assist"; }
    static String /*@b*/shared() { return "shared"; }
    static String /*@d*/pkgPrivate() { return "pkgPrivate"; }
}
//// FILE app/src/main/java/p/User.java
package p;
public class User { public static String use() { return new Helper().assist() + Helper.pkgPrivate() + new Local2().clash() + Api.toApp(); } }
class /*@f*/Local2 { String clash() { return "app Local2.clash"; } }
//// FILE app/src/main/java/app/Main.java
package app;
public class Main { public static void main(String[] args) { System.out.println(p.Api.call(1)); System.out.println(p.User.use()); } }
