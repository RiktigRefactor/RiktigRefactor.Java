public class Program {
    static int /*keep:|*/twice(int value) {
        return value * 2;
    }

    static int /*|*/thrice(int value) {
        return value * 3;
    }

    public static void main(String[] args) {
        if (twice(1) != 2 || thrice(1) != 3) {
            throw new AssertionError();
        }
    }
}
