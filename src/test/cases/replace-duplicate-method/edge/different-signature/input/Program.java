public class Program {
    static int /*keep:|*/twice(int value) {
        return value * 2;
    }

    static long /*|*/twiceLong(long value) {
        return value * 2;
    }

    public static void main(String[] args) {
        if (twice(2) != 4 || twiceLong(3_000_000_000L) != 6_000_000_000L) {
            throw new AssertionError();
        }
    }
}
