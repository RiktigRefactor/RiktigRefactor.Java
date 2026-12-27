import java.beans.PropertyEditorSupport;

public class Program {
    static class Shortener extends PropertyEditorSupport {
        @Override
        public void setAsText(String text) {
            setValue(/*|*/shorten(text));
        }

        private static String shorten(String text) {
            return text.substring(0, 1);
        }
    }

    public static void main(String[] args) {
        var shortener = new Shortener();
        shortener.setAsText("text");
        if (!shortener.getValue().equals("t")) {
            throw new AssertionError();
        }
    }
}
