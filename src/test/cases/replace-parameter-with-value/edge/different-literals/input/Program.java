public class Program {
    static String tag(String text, String /*|*/suffix) {
        return text + suffix;
    }

    public static void main(String[] args) {
        if (!tag("a", "!").equals("a!") || !tag("b", "?").equals("b?")) {
            throw new AssertionError();
        }
    }
}
