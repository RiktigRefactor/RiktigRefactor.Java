public class Program {
    public static void main(String[] args) {
        int a = 1;
        int b = 2;
        /*[*/a += b;
        b += a;/*]*/
        int mixResult = a + b;
        if (mixResult != 8) {
            throw new AssertionError(mixResult);
        }
    }
}
