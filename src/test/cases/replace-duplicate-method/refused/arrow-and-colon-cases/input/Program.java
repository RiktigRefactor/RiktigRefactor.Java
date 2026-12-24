public class Program {
    private static int /*|*/first(int n) {
        int result = 0;
        switch (n) {
            case 1:
                result += 1;
            default:
                result += 10;
        }
        return result;
    }

    private static int /*keep:|*/second(int n) {
        int result = 0;
        switch (n) {
            case 1 -> result += 1;
            default -> result += 10;
        }
        return result;
    }

    public static void main(String[] args) {
        if (first(1) != 11 || second(1) != 1) {
            throw new AssertionError();
        }
    }
}
