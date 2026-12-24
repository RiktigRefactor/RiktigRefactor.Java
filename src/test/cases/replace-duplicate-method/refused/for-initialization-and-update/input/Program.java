public class Program {
    private static int /*|*/before(int n) {
        for (n++; ; ) {
            if (n > 5) {
                return n;
            }
            n += 5;
        }
    }

    private static int /*keep:|*/after(int n) {
        for (; ; n++) {
            if (n > 5) {
                return n;
            }
            n += 5;
        }
    }

    public static void main(String[] args) {
        if (before(5) != 6 || after(5) != 11) {
            throw new AssertionError();
        }
    }
}
