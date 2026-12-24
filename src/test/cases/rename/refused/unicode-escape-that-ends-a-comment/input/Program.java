public class Program {
    static String /*|*/name() {
        // The next statement is code \u000a String name = "local";
        return name;
    }

    public static void main(String[] args) {
        if (!name().equals("local")) {
            throw new AssertionError(name());
        }
    }
}
