public class Program {
    public static void main(String[] args) {
        int a = 1;
        int b = 2;
        if (args.length == 0) { /*[*/a += b; b += a;/*]*/ }
        if (a != 3 || b != 5) {
            throw new AssertionError(a + " " + b);
        }
    }
}
