public class Program {
    static int size(String text) {
        int size;
        if (/*[*/text.isEmpty() && false/*]*/) {
            return size;
        }
        return 0;
    }

    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        check(size("abc") == 0);
    }
}
