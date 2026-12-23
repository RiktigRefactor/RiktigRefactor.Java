public class Program {
    static int printed = 0;

    static void f(int x) {
        if (x != 0) {
            /*[*/if (x > 0) {
                return;
            }
            printed += 10;/*]*/
        }
        printed++;
    }

    public static void main(String[] args) throws Exception {
        f(1);
        f(-1);
        if (printed != 11) {
            throw new AssertionError();
        }
    }
}
