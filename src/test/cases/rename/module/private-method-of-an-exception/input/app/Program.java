package app;

public class Program {
    static class Failure extends RuntimeException {
        private int /*|*/total() {
            return 1;
        }

        int all() {
            return total();
        }
    }

    public static void main(String[] args) {
        if (new Failure().all() != 1) {
            throw new AssertionError();
        }
    }
}
