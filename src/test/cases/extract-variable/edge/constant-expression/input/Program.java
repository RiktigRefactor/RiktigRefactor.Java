public class Program {
    public static void main(String[] args) {
        int v = 2 + /*[*/3 * 4/*]*/;
        if (v != 14) {
            throw new AssertionError(v);
        }
    }
}
