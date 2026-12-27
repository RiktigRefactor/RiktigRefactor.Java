import java.util.logging.Formatter;
import java.util.logging.LogRecord;

public class Program {
    static class Short extends Formatter {
        @Override
        public String format(LogRecord entry) {
            return /*|*/shorten(entry.getMessage());
        }

        private static String shorten(String text) {
            return text.substring(0, 1);
        }
    }

    public static void main(String[] args) {
        if (!new Short().format(new LogRecord(java.util.logging.Level.INFO, "text")).equals("t")) {
            throw new AssertionError();
        }
    }
}
