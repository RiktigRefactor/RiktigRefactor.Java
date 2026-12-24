public class Program {
    static int /*|*/version() {
        return 42;
    }

    public static void main(String[] args) {
        if (version() != 42 || System.getProperty("version") != null) {
            throw new AssertionError();
        }
    }
}
