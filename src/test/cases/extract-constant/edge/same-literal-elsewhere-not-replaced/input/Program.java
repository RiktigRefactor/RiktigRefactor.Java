public class Program {
    public static void main(String[] args) {
        int a = 10;
        int b = a + /*[*/10/*]*/;
        int c = b + 10;
        if (c != 30) {
            throw new AssertionError(c);
        }
    }
}
