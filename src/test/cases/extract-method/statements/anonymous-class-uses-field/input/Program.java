public class Program {
    int count = 10;

    int run() {
        /*[*/Runnable increment = new Runnable() {
            @Override
            public void run() {
                count++;
            }
        };
        increment.run();/*]*/
        return count;
    }

    public static void main(String[] args) {
        int result = new Program().run();
        if (result != 11) {
            throw new AssertionError(result);
        }
    }
}
