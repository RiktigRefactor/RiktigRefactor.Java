public class Program {
    static int checked(int value) {
        assert value > 0;
        return value;
    }

    public static void main(String[] args) {
        int result = /*|*/checked(1);
        if (result != 1) {
            throw new AssertionError();
        }
    }
}
