public class Program {
    public static void /*keep:|*/main(String[] args) {
        if (other(1) != 1) {
            throw new AssertionError();
        }
    }

    static int helper(int value) {
        return value;
    }

    public static void /*|*/run(String[] args) {
        if (other(1) != 1) {
            throw new AssertionError();
        }
    }

    static int other(int value) {
        return helper(value);
    }
}
