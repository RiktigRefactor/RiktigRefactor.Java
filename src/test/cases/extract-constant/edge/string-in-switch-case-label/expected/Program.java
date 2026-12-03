public class Program {
    static final java.lang.String HELLO = "hello";

    public static void main(String[] args) {
        String s = "hello";
        int r = 0;
        switch (s) {
            case HELLO:
                r = 1;
                break;
            default:
                r = 2;
        }
        if (r != 1) {
            throw new AssertionError(r);
        }
    }
}
