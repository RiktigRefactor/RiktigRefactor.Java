import javax.swing.UIDefaults;
import javax.swing.UIDefaults.ProxyLazyValue;

public class Program {
    public static class /*|*/Factory {
        public static String make() {
            return "made";
        }
    }

    public static void main(String[] args) {
        UIDefaults defaults = new UIDefaults();
        defaults.put("ClassLoader", Program.class.getClassLoader());
        String factory = "Program$Factory";
        if (!"made".equals(new ProxyLazyValue(factory, "make").createValue(defaults))) {
            throw new AssertionError();
        }
    }
}
