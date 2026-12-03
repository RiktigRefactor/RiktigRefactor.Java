public class Program {
    public static void main(String[] args) {
        int a = 1;
        int v = /*[*/a + 2/*]*/;
        if (v != 3) {
            throw new AssertionError(v);
        }
    }
}
