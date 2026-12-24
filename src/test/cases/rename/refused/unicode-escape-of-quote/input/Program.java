public class Program {
    static String /*|*/name() {
        return "\u005c"name + name";
    }

    public static void main(String[] args) {
        if (name().length() != 12) {
            throw new AssertionError(name());
        }
    }
}
