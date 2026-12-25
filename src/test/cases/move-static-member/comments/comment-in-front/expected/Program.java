public class Program {
    static final int ONE = 1;

    static class Target {
        /* a pair */ static final int TWO = 2;
    }

    public static void main(String[] args) {
        if (!(Program.Target.TWO == ONE + 1)) {
            throw new AssertionError();
        }
    }
}
