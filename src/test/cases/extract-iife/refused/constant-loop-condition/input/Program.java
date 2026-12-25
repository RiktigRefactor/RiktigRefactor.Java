public class Program {
    static char first(String text) {
        while (/*[*/!false/*]*/) {
            if (text.length() == 1) {
                return text.charAt(0);
            }
            text = text.substring(1);
        }
    }

    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        check(first("abc") == 'c');
    }
}
