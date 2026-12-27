// ATTACK a rename --new-name LogSetup
// ATTACK b rename --new-name Parser
// ATTACK c rename --new-name Record2
// ATTACK d rename --new-name load
// ATTACK e rename --new-name Plug
// ATTACK f rename --new-name Laf2
// MAIN app.Main
//// FILE app/Main.java
package app;
import java.io.*;
import java.util.*;
public class Main {
    public static class /*@a*/LogCfg { public LogCfg() { System.out.println("LogCfg ran"); } }
    public static class /*@b*/Reader extends org.xml.sax.helpers.XMLFilterImpl { }
    static class /*@c*/Data implements Serializable { private static final long serialVersionUID = 1L; int v = 3; }
    static class Kept implements Serializable {
        private static final long serialVersionUID = 1L;
        int /*@d*/payload = 7;
        private static final ObjectStreamField[] serialPersistentFields = { new ObjectStreamField("payload", int.class) };
    }
    public static class /*@e*/Plugin { public String toString() { return "plugin"; } }
    public static class /*@f*/Laf extends javax.swing.plaf.metal.MetalLookAndFeel { }
    @SuppressWarnings("deprecation")
    public static void main(String[] args) throws Throwable {
        System.setProperty("java.util.logging.config.class", "app.Main$LogCfg");
        java.util.logging.Logger.getLogger("x").fine("f");
        System.out.println(org.xml.sax.helpers.XMLReaderFactory.createXMLReader("app.Main$Reader").getClass() != null);
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); new ObjectOutputStream(bo).writeObject(new Data());
        ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bo.toByteArray()));
        in.setObjectInputFilter(ObjectInputFilter.Config.createFilter("app.Main$Data;!*"));
        try { System.out.println(((Data) in.readObject()).v); } catch (InvalidClassException e) { System.out.println("rejected"); }
        bo = new ByteArrayOutputStream();
        try { new ObjectOutputStream(bo).writeObject(new Kept()); System.out.println("written " + bo.size()); } catch (IOException e) { System.out.println(e.getClass().getSimpleName()); }
        String pkg = "app.Main$"; System.out.println(Class.forName(pkg + "Plug" + "in").getDeclaredConstructor().newInstance());
        try { javax.swing.UIManager.setLookAndFeel("app.Main$Laf"); System.out.println("laf set"); } catch (Throwable e) { System.out.println(e.getClass().getSimpleName()); }
    }
}
