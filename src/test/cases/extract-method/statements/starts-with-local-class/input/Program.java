public class Program {
    int base = 10;

    int run() {
        /*[*/class Doubler {
            int twice(int value) {
                return value * 2;
            }
        }
        base = new Doubler().twice(base);/*]*/
        return base;
    }

    public static void main(String[] args) {
        int result = new Program().run();
        if (result != 20) {
            throw new AssertionError(result);
        }
    }
}
