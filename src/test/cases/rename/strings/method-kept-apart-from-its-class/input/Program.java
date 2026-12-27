import java.util.Map;
import java.util.Properties;
import javax.swing.UIDefaults;
import javax.swing.UIDefaults.ProxyLazyValue;

public class Program {
    public static class Factory {
        public static String /*|*/make() {
            return "made";
        }
    }

    public static void main(String[] args) {
        UIDefaults defaults = new UIDefaults();
        defaults.put("ClassLoader", Program.class.getClassLoader());
        Map<String, String> classes = Map.of("factory", "Program$Factory");
        Properties methods = new Properties();
        methods.setProperty("factory", "make");
        ProxyLazyValue value = new ProxyLazyValue(classes.get("factory"), methods.getProperty("factory"));
        if (!"made".equals(value.createValue(defaults))) {
            throw new AssertionError();
        }
    }
}
