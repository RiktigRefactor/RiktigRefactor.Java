public class Program {
    static final int ONE = 1; // alone

    static class Target {
        static final int TWO = 2; // a pair
    }

    public static void main(String[] args) {
        if (!(Program.Target.TWO == ONE + 1)) {
            throw new AssertionError();
        }
    }
}
