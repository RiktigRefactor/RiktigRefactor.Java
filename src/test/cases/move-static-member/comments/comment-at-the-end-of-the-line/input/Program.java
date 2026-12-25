public class Program {
    static final int /*|*/TWO = 2; // a pair
    static final int ONE = 1; // alone

    static class Target {}

    public static void main(String[] args) {
        if (!(TWO == ONE + 1)) {
            throw new AssertionError();
        }
    }
}
