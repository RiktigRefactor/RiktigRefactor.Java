public class Program {
    static int total;

    private static int four() { return 4; }
    static { total++; }  static { total++; }

    public static void main(String[] args) {
        if (four() != 4 || total != 2) {
            throw new AssertionError();
        }
    }
}
