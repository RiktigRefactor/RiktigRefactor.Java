public class Program {
    static int choose(boolean known) {
        int value;
        if (known) {
            value = 1;
        } else {
            /*[*/throw new IllegalStateException("unknown");/*]*/
        }
        return value;
    }

    public static void main(String[] args) {
        int value = choose(true);
        if (value != 1) {
            throw new AssertionError(value);
        }
    }
}
