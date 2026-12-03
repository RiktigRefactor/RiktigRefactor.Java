public class Program {
    public static void main(String[] args) {
        int v = 2 * /*[*/3/*]*/;
        if (v != 6) {
            throw new AssertionError(v);
        }
    }
}
