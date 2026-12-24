import java.util.ListResourceBundle;
import java.util.ResourceBundle;

public class Program {
    public static class /*|*/Messages extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"hi", "there"}};
        }
    }

    public static void main(String[] args) {
        var bundle = ResourceBundle.getBundle(
                "Program$Messages", java.util.Locale.ROOT, Program.class.getClassLoader());
        if (!bundle.getString("hi").equals("there")) {
            throw new AssertionError();
        }
    }
}
