// ATTACK bean rename --new-name OrderInfo
// ATTACK beancls rename --new-name Purchase
// ATTACK editor rename --new-name ColorText
// ATTACK edited rename --new-name Paint
// ATTACK mx rename --new-name of
// ATTACK mxattr rename --new-name getSize
// ATTACK ui rename --new-name make
// ATTACK mref rename --new-name bump
// ATTACK scap rename --new-name zed
// ATTACK close rename --new-name dispose
// ATTACK clone rename --new-name clone
// ATTACK eq rename --new-name equals
// ATTACK ex rename --new-name getMessage
// ATTACK fin rename --new-name finalize
// ATTACK tostr rename --new-name toString
// ATTACK run rename --new-name run
// ATTACK prox rename --new-name hello
// ATTACK enumv rename --new-name GREEN
// ATTACK evt rename --new-name grow
//// FILE Main.java
import java.beans.*; import java.util.*; import java.io.*; import java.util.function.*; import java.lang.management.*; import javax.management.*; import javax.management.openmbean.*; import java.lang.reflect.*;
public class Main {
  public static class /*@beancls*/Order { } 
  public static class /*@bean*/OrderBeanInfo extends SimpleBeanInfo { public BeanDescriptor getBeanDescriptor() { var d = new BeanDescriptor(Main.Order.class); d.setDisplayName("custom"); return d; } }
  public static class /*@edited*/Color { } 
  public static class /*@editor*/ColorEditor extends PropertyEditorSupport { }
  public static class Size { final int n; Size(int n) { this.n = n; } public int getN() { return n; } public static Size /*@mx*/from(CompositeData d) { return new Size((Integer) d.get("n")); } }
  public interface StoreMXBean { Size /*@mxattr*/getBig(); void setBig(Size s); }
  public static class Store implements StoreMXBean { Size s = new Size(1); public Size getBig() { return s; } public void setBig(Size x) { s = x; } }
  public static class MyUI extends javax.swing.plaf.basic.BasicButtonUI { public static javax.swing.plaf.ComponentUI /*@ui*/createUI(javax.swing.JComponent c) { return new MyUI(); } }
  interface SF extends Supplier<String>, Serializable {}
  static String /*@mref*/text() { return "t"; }
  static byte[] ser(Object o) throws Exception { var b = new ByteArrayOutputStream(); try (var s = new ObjectOutputStream(b)) { s.writeObject(o); } return b.toByteArray(); }
  static SF cap(String /*@scap*/cap) { return () -> cap; }
  static class R implements AutoCloseable { public void close() {} void /*@close*/end() { System.out.println("end"); } }
  static class K implements Cloneable { protected Object /*@clone*/copy() { return this; } }
  static class Eq { public boolean /*@eq*/same(Object o) { return true; } }
  static class Ex extends RuntimeException { public String /*@ex*/text() { return "T"; } }
  static class Fi { protected void /*@fin*/fin() {} } static class Ts { public String /*@tostr*/show() { return "show"; } }
  static class Th extends Thread { public void /*@run*/go() { System.out.println("go"); } }
  interface Greeter { String /*@prox*/hi(); }
  enum Col { /*@enumv*/RED, BLUE }
  public static class Tgt { int n; public void /*@evt*/inc() { n++; } }
  public static void main(String[] a) throws Exception {
    System.setProperty("java.awt.headless", "true");
    System.out.println(Introspector.getBeanInfo(Order.class).getBeanDescriptor().getDisplayName().equals("custom"));
    System.out.println(PropertyEditorManager.findEditor(Color.class) != null);
    var srv = ManagementFactory.getPlatformMBeanServer(); var on = new ObjectName("a:type=S"); 
    try { srv.registerMBean(new Store(), on); var px = JMX.newMXBeanProxy(srv, on, StoreMXBean.class); px.setBig(new Size(7)); System.out.println(px.getBig().n); } catch (Exception e) { System.out.println(e.getClass()); }
    javax.swing.UIManager.put("ButtonUI", MyUI.class.getName()); System.out.println(new javax.swing.JButton("x").getUI().getClass() == MyUI.class);
    var f = new File("../lambda.ser"); SF s = Main::text, c = cap("cc");
    if (!f.exists()) java.nio.file.Files.write(f.toPath(), ser(new Object[] {s, c}));
    try (var in = new ObjectInputStream(new FileInputStream(f))) { for (Object o : (Object[]) in.readObject()) System.out.println(((SF) o).get()); } catch (Exception e) { System.out.println("old lambda lost"); }
    try (var r = new R()) { r.end(); } new K().copy(); System.out.println(new Eq().equals("")); System.out.println(new Ex().getMessage()); new Ex().text(); new Fi().fin(); System.out.println(new Ts().show().length()); System.out.println(new Ts().toString().startsWith("Main"));
    var t = new Th(); t.start(); t.join(); t.go(); new Eq().same(null);
    Greeter g = (Greeter) Proxy.newProxyInstance(Main.class.getClassLoader(), new Class<?>[] {Greeter.class}, (p, m, args) -> "proxied"); System.out.println(g.hi());
    System.out.println(Col.RED.compareTo(Col.BLUE)); var m = new EnumMap<Col, Integer>(Col.class); m.put(Col.BLUE, 1); m.put(Col.RED, 2); System.out.println(m.values());
    var tg = new Tgt(); EventHandler.create(Runnable.class, tg, "inc").run(); System.out.println(tg.n);
  }
}
