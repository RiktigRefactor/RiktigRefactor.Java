public class Program {
    static int total;

    private static int /*keep:|*/four() { return 4; }
    static { total++; } private static int /*|*/vier() { return 4; } static { total++; }

    public static void main(String[] args) {
        if (vier() != 4 || total != 2) {
            throw new AssertionError();
        }
    }
}
