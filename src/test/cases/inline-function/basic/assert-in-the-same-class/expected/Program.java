public class Program {
    static int checked(int value) {
        assert value > 0;
        return value;
    }

    public static void main(String[] args) {
        int value = 1;
        assert value > 0;
        int result = value;
        if (result != 1) {
            throw new AssertionError();
        }
    }
}
