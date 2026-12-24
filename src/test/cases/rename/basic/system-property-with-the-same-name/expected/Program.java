public class Program {
    static int release() {
        return 42;
    }

    public static void main(String[] args) {
        if (release() != 42 || System.getProperty("version") != null) {
            throw new AssertionError();
        }
    }
}
