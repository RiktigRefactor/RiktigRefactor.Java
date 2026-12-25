public class Program {
    /** Doubles, unlike {@link #thrice(int)}. */
    static int /*|*/twice(int value) {
        return value * 2;
    }

    /** Triples a value. */
    static int thrice(int value) {
        return value * 3;
    }

    public static void main(String[] args) {
        if (twice(2) != 4) {
            throw new AssertionError();
        }
    }
}
