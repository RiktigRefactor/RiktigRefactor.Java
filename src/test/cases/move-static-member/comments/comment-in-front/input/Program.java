public class Program {
    /* a pair */ static final int /*|*/TWO = 2;
    static final int ONE = 1;

    static class Target {}

    public static void main(String[] args) {
        if (!(TWO == ONE + 1)) {
            throw new AssertionError();
        }
    }
}
