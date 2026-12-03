public class Program {
    static int count(String... /*|*/names) {
        return names.length;
    }

    public static void main(String[] args) {
        if (count("a") != 1) {
            throw new AssertionError();
        }
    }
}
