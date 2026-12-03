public class Program {
    static int /*|*/field = 1;

    public static void main(String[] args) {
        if (field != 1) {
            throw new AssertionError(field);
        }
    }
}
