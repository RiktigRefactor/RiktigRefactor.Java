public class Program {
    static int last = 0;

    static int f(int x) {
        int n = x;
        /*[*/try {
            if (x > 0) {
                return n;
            }
            n = 7;
            return n;
        } finally {
            n = 99;
            last = n;
        }/*]*/
    }

    public static void main(String[] args) throws Exception {
        if (f(1) != 1 || last != 99 || f(0) != 7) {
            throw new AssertionError();
        }
    }
}
