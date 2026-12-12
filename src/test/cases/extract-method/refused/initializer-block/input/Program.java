public class Program {
    static int doubled;

    static {
        int value = 2;
        doubled = /*[*/value * 2/*]*/;
    }

    public static void main(String[] args) {
        if (doubled != 4) {
            throw new AssertionError(doubled);
        }
    }
}
