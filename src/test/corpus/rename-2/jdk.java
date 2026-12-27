// ATTACK a rename --new-name load
// ATTACK b rename --new-name Greeter
// ATTACK c rename --new-name Purchase
// ATTACK d rename --new-name Maker
// ATTACK e rename --new-name build
// ATTACK f rename --new-name hits
// ATTACK g rename --new-name triple
// ATTACK h rename --new-name sum
// ATTACK i rename --new-name sum
// ATTACK j rename --new-name sum
// ATTACK k rename --new-name Starter
// ATTACK l rename --new-name begin
// ATTACK m rename --new-name PurchaseEditor
// ATTACK n rename --new-name GreetMBean
// ATTACK o rename --new-name MyDigest2
// ATTACK p rename --new-name Words
// ATTACK q rename --new-name shown
// MAIN app.Main
//// FILE META-INF/MANIFEST.MF
Manifest-Version: 1.0
Main-Class: app.Main
Premain-Class: app.Main$Boot
//// FILE app/Words_en.properties
k=v
//// FILE app/Main.java
package app;
import java.io.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.atomic.*;
public class Main {
    static class Data implements Serializable {
        private static final long serialVersionUID = 1L;
        int /*@a*/payload = 7;
        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException { ObjectInputStream.GetField f = in.readFields(); payload = f.get("payload", -1) + 1; }
    }
    public interface HelloMBean { int getCount(); }
    public interface /*@n*/Hello2MBean { int getCount(); }
    public static class /*@b*/Hello implements HelloMBean { public int getCount() { return 1; } }
    public static class Hello2 implements Hello2MBean { public int getCount() { return 2; } }
    public static class /*@c*/Order { }
    public static class OrderEditor extends java.beans.PropertyEditorSupport { }
    public static class Order2 { }
    public static class /*@m*/Order2Editor extends java.beans.PropertyEditorSupport { }
    public static class /*@d*/Factory { public static String /*@e*/make() { return "made"; } }
    static class Counter { volatile int /*@f*/count; }
    static int /*@g*/twice(int x) { return x * 2; }
    static class /*@k*/Boot { public static void /*@l*/premain(String a) { } }
    public static class /*@o*/MyDigest extends java.security.MessageDigestSpi {
        protected void engineUpdate(byte b) { } protected void engineUpdate(byte[] b, int o, int l) { } protected byte[] engineDigest() { return new byte[] {42}; } protected void engineReset() { }
    }
    public static class /*@p*/Texts extends ListResourceBundle { protected Object[][] getContents() { return new Object[][] {{"k", "class bundle"}}; } }
    static class Shown { String /*@q*/display() { return "display"; } }
    public static void main(String[] args) throws Throwable {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); new ObjectOutputStream(bo).writeObject(new Data());
        System.out.println(((Data) new ObjectInputStream(new ByteArrayInputStream(bo.toByteArray())).readObject()).payload);
        var server = java.lang.management.ManagementFactory.getPlatformMBeanServer();
        try { server.registerMBean(new Hello(), new javax.management.ObjectName("app:type=Hello")); System.out.println("registered"); } catch (Exception e) { System.out.println(e.getClass().getSimpleName()); }
        try { server.registerMBean(new Hello2(), new javax.management.ObjectName("app:type=Hello2")); System.out.println("registered"); } catch (Exception e) { System.out.println(e.getClass().getSimpleName()); }
        System.out.println(java.beans.PropertyEditorManager.findEditor(Order.class) != null);
        System.out.println(java.beans.PropertyEditorManager.findEditor(Order2.class) != null);
        System.out.println(new javax.swing.UIDefaults.ProxyLazyValue("app.Main$Factory", "make").createValue(null));
        AtomicIntegerFieldUpdater<Counter> up = AtomicIntegerFieldUpdater.newUpdater(Counter.class, "count"); Counter c = new Counter(); up.incrementAndGet(c); System.out.println(c.count);
        System.out.println((int) MethodHandles.lookup().findStatic(Main.class, "twice", MethodType.methodType(int.class, int.class)).invoke(4));
        String s = "😀😀"; int /*@h*/total = 1; total += s.length(); System.out.println(total);
        String t = """
            total "total" \
            total"""; int /*@i*/acc = t.length(); /* 😀 */ acc++; System.out.println(acc + t);
        char q = '\\'; String u = "\\u0041 \u0041"; int /*@j*/cnt = u.length() + q; System.out.println(cnt);
        java.security.Provider prov = new java.security.Provider("P", "1", "i") { { put("MessageDigest.FOO", "app.Main$MyDigest"); } };
        System.out.println(java.security.MessageDigest.getInstance("FOO", prov).digest()[0]);
        System.out.println(ResourceBundle.getBundle("app.Main$Texts").getString("k") + ResourceBundle.getBundle("app.Words", Locale.ENGLISH).getString("k"));
        Object o = new Shown(); System.out.println(o.getClass().getDeclaredMethods().length + new Shown().display());
    }
}
