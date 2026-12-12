public class Program {
    static int length(Object value) {
        /*[*/if (!(value instanceof String text)) {
            throw new IllegalArgumentException();
        }/*]*/
        return text.length();
    }

    public static void main(String[] args) {
        int length = length("ab");
        if (length != 2) {
            throw new AssertionError(length);
        }
    }
}
