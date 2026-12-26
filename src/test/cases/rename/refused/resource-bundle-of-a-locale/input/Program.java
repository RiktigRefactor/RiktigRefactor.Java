import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.ResourceBundle;

public class Program {
    public static class Texts extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"hi", "hello"}};
        }
    }

    public static class /*|*/Texts_de extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"hi", "hallo"}};
        }
    }

    public static void main(String[] args) {
        var bundle = ResourceBundle.getBundle("Program$Texts", Locale.GERMAN, Program.class.getClassLoader());
        if (!bundle.getString("hi").equals("hallo")) {
            throw new AssertionError(bundle.getString("hi"));
        }
    }
}
