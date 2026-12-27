// ATTACK a rename --new-name FastImpl
// ATTACK b rename --new-name Renamed
// ATTACK c rename --new-name Renamed
// ATTACK d rename --new-name Renamed
// ATTACK e rename --new-name renamed
// ATTACK f rename --new-name title
// ATTACK g rename --new-name GREEN
// ATTACK h rename --new-name serialVersionUID
// ATTACK i rename --new-name readResolve
// ATTACK j rename --new-name Renamed
// ATTACK k rename --new-name renamedField
// ATTACK l move-static-member --target app.Other
// ATTACK m rename --new-name main
// ATTACK n rename --new-name writeReplace
// MAIN app.Main
//// FILE src/main/java/app/Main.java
package app;
import java.io.*;
import java.util.*;
class /*@c*/ByForName { public String toString() { return "ByForName"; } }
class /*@d*/InXml { }
class /*@j*/InProps { }
class Bean { private String name = "n"; public String /*@e*/getName() { return name; } }
enum Color { /*@g*/RED, BLUE }
class Data implements Serializable {
    private static final long /*@h*/version = 1L;
    int /*@k*/payload = 7;
    Object /*@i*/resolve() { return "resolved"; }
    Object /*@n*/replace() { return "replaced"; }
}
class Launch0 { public static void main(String[] a) { System.out.println("Launch0.main"); } }
class Launch extends Launch0 { static void /*@m*/start(String[] a) { System.out.println("Launch.start"); } }
class Other { }
public class Main {
    static String /*@l*/moved() { return "moved"; }
    static String /*@f*/label() { return "label"; }
    public static void main(String[] args) throws Exception {
        for (Service s : ServiceLoader.load(Service.class)) System.out.println("service " + s.name());
        System.out.println(Class.forName("app.ByForName").getDeclaredConstructor().newInstance());
        Properties p = new Properties(); try (InputStream in = Main.class.getResourceAsStream("/app.properties")) { p.load(in); }
        System.out.println(Class.forName(p.getProperty("handler")).getSimpleName().length());
        String xml = new String(Main.class.getResourceAsStream("/beans.xml").readAllBytes());
        java.util.regex.Matcher mt = java.util.regex.Pattern.compile("class=\"([^\"]+)\"").matcher(xml);
        while (mt.find()) System.out.println("xml ok " + (Class.forName(mt.group(1)) != null));
        System.out.println(Bean.class.getMethod("getName").invoke(new Bean()));
        System.out.println(Color.valueOf("RED").ordinal());
        System.out.println(ObjectStreamClass.lookup(Data.class).getSerialVersionUID() == 1L);
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); new ObjectOutputStream(bo).writeObject(new Data());
        Object back = new ObjectInputStream(new ByteArrayInputStream(bo.toByteArray())).readObject();
        System.out.println(back instanceof Data);
        Launch.main(args); Launch.start(args);
        System.out.println(Main.class.getDeclaredMethod("moved").invoke(null) + label() + moved());
        System.out.println(new java.beans.PropertyDescriptor("name", Bean.class, "getName", null).getName());
    }
}
//// FILE src/main/java/app/Service.java
package app;
public interface Service { String name(); }
//// FILE src/main/java/app/Plugins.java
package app;
public class Plugins {
    public static class /*@a*/Impl implements Service { public String name() { return "Impl"; } }
    public static class /*@b*/Nested implements Service { public String name() { return "Nested"; } }
}
//// FILE src/main/resources/META-INF/services/app.Service
app.Plugins$Impl
# comment
app.Plugins$Nested
//// FILE src/main/resources/app.properties
handler=app.InProps
//// FILE src/main/resources/beans.xml
<beans><bean id="x" class="app.InXml"/></beans>
