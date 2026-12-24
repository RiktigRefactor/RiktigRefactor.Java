public class Program {
    public static int /*|*/twice(int value) {
        return value * 2;
    }

    public static void main(String[] args) {
        if (twice(21) != 42) {
            throw new AssertionError();
        }
    }
}
