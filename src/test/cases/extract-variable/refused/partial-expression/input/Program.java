public class Program {
    public static void main(String[] args) {
        int a = 1, b = 2, c = 3;
        int v = a + /*[*/b + c/*]*/;
        if (v != 6) {
            throw new AssertionError(v);
        }
    }
}
