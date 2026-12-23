public class Program {
    static int f(int x) {
        int n;
        /*[*/n = x;
        return n;/*]*/
    }

    public static void main(String[] args) throws Exception {
        if (f(1) != 1) {
            throw new AssertionError();
        }
    }
}
