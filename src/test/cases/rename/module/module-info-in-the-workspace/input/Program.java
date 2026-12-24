public class Program {
    static int /*|*/count() {
        return 3;
    }

    public static void main(String[] args) {
        if (count() != 3) {
            throw new AssertionError();
        }
    }
}
