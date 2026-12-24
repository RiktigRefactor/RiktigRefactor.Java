public class Program {
    static int size() {
        return 3;
    }

    public static void main(String[] args) {
        if (size() != 3) {
            throw new AssertionError();
        }
    }
}
