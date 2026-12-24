public class Program {
    static int /*keep:|*/twice(int value) {
        return value * 2;
    }

    static class Inner {
        static int /*|*/doubled(int value) {
            return value * 2;
        }
    }

    public static void main(String[] args) {
        if (twice(1) != 2 || Inner.doubled(1) != 2) {
            throw new AssertionError();
        }
    }
}
