public class Program {
    int count = 10;

    int run() {
        bump();
        return count;
    }

    private void bump() {
        Runnable increment = new Runnable() {
            @Override
            public void run() {
                count++;
            }
        };
        increment.run();
    }

    public static void main(String[] args) {
        int result = new Program().run();
        if (result != 11) {
            throw new AssertionError(result);
        }
    }
}
