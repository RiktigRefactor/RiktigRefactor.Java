import java.util.logging.LogManager;

public class Program {
    static boolean ran;

    public static class /*|*/LogConfiguration {
        public LogConfiguration() {
            ran = true;
        }
    }

    public static void main(String[] args) throws Exception {
        Thread.currentThread().setContextClassLoader(Program.class.getClassLoader());
        System.setProperty("java.util.logging.config.class", "Program$" + "LogConfiguration");
        try {
            LogManager.getLogManager().readConfiguration();
        } finally {
            System.clearProperty("java.util.logging.config.class");
        }
        if (!ran) {
            throw new AssertionError();
        }
    }
}
