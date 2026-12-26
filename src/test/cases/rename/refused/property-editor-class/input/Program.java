import java.beans.PropertyEditorManager;
import java.beans.PropertyEditorSupport;

public class Program {
    public static class Color {}

    public static class /*|*/ColorEditor extends PropertyEditorSupport {}

    public static void main(String[] args) {
        if (PropertyEditorManager.findEditor(Color.class) == null) {
            throw new AssertionError();
        }
    }
}
