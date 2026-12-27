// ATTACK entry rename --new-name Launcher
// ATTACK entry2 rename --new-name Starter
// ATTACK inh rename --new-name Boot
// ATTACK bean rename --new-name OrderInfo
// ATTACK bundle rename --new-name Texts_de
// ATTACK editor rename --new-name ColorText
// ATTACK mainv rename --new-name main
// ATTACK mainv2 rename --new-name main
// ATTACK ctorprop rename --new-name getTitle
// ATTACK from rename --new-name build
// ATTACK res rename --new-name Resource2
// ATTACK ign rename --new-name IGN
// ATTACK gentop rename --new-name B
// ATTACK slam rename --new-name bump
//// FILE Main.java
import java.beans.*; import java.util.*; import java.io.*;
import java.util.function.*;
public class Main {
  static class /*@gentop*/C { public String toString() { return "Main.C"; } }
  static class Color { String n; Color(String n) { this.n = n; } }
  static class /*@editor*/ColorEditor extends PropertyEditorSupport { public String getAsText() { return "red"; } }
  static class /*@res*/Res { }
  interface SF extends Supplier<String>, Serializable {}
  static SF /*@slam*/make() { return () -> "s"; }
  public static class Person { private final String n; @ConstructorProperties({"name"}) public Person(String n) { this.n = n; } public String /*@ctorprop*/getName() { return n; } }
  static int /*@mainv*/run(String... a) { return 3; }
  static void /*@ign*/go() { }
  public static void main(String[] a) throws Exception {
    var o = Runtime.getRuntime();
    for (String c : List.of("Entry", "Inh", "Files1")) {
      var p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-cp", System.getProperty("java.class.path"), "p.E".substring(0, 0) + new StringBuilder(c)).redirectErrorStream(true).start();
      System.out.println(new String(p.getInputStream().readAllBytes()));
    }
    System.out.println(Introspector.getBeanInfo(Order.class).getBeanDescriptor().getDisplayName());
    System.out.println(ResourceBundle.getBundle("Texts", Locale.GERMAN).getString("hi"));
    System.out.println(PropertyEditorManager.findEditor(Color.class) != null);
    System.out.println(Main.class.getResource("Main$Res.class") != null);
    System.out.println(new C()); System.out.println(run()); go(); 
    var b = new ByteArrayOutputStream(); var e = new XMLEncoder(b); e.writeObject(new Person("Al")); e.close();
    System.out.println(((Person) new XMLDecoder(new ByteArrayInputStream(b.toByteArray())).readObject()).n);
    var m = SF.class; SF s = make(); var w = s.getClass().getDeclaredMethod("writeReplace"); w.setAccessible(true);
    System.out.println(((java.lang.invoke.SerializedLambda) w.invoke(s)).getImplMethodName());
  }
}
//// FILE Entry.java
class /*@entry*/Entry { public static void main(String[] a) { System.out.println("entry runs"); } }
//// FILE Files1.java
class /*@entry2*/Files1 { void main() { System.out.println("files1 runs"); } }
//// FILE Inh.java
class InhBase { public static void main(String[] a) { System.out.println("inherited runs"); } }
class /*@inh*/Inh extends InhBase { static int /*@mainv2*/begin() { return 1; } }
//// FILE Order.java
import java.beans.*;
public class Order { }
class Dummy { }
//// FILE OrderBeanInfo.java
import java.beans.*;
class /*@bean*/OrderBeanInfo extends SimpleBeanInfo { public BeanDescriptor getBeanDescriptor() { var d = new BeanDescriptor(Order.class); d.setDisplayName("custom"); return d; } }
//// FILE Bundles.java
import java.util.*;
class Texts extends ListResourceBundle { public Texts() {} protected Object[][] getContents() { return new Object[][] {{"hi", "hello"}}; } }
class /*@bundle*/Texts_ge extends ListResourceBundle { public Texts_ge() {} protected Object[][] getContents() { return new Object[][] {{"hi", "hallo"}}; } }
