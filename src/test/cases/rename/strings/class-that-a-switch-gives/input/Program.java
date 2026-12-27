import javax.swing.UIDefaults;
import javax.swing.UIDefaults.ProxyLazyValue;

public class Program {
    public static class /*|*/Factory {}

    public static void main(String[] args) {
        UIDefaults defaults = new UIDefaults();
        defaults.put("ClassLoader", Program.class.getClassLoader());
        String name =
                switch (args.length) {
                    case 0 -> "Program$Factory";
                    default -> args[0];
                };
        if (new ProxyLazyValue(name).createValue(defaults) == null) {
            throw new AssertionError();
        }
    }
}
