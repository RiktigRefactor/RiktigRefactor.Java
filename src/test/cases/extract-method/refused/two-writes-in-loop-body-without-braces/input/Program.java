public class Program {
    public static void main(String[] args) {
        int[] counts = {1, 2};
        int a = 0;
        int b = 0;
        for (int count : counts)
            /*[*/if (count > 0) {
                a += count;
                b += a;
            }/*]*/
        if (a != 3 || b != 4) {
            throw new AssertionError(a + " " + b);
        }
    }
}
