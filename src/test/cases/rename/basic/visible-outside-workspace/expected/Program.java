public class Program {
    public static int doubled(int value) {
        return value * 2;
    }

    public static void main(String[] args) {
        if (doubled(21) != 42) {
            throw new AssertionError();
        }
    }
}
