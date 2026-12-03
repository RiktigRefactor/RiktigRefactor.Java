public class Program {
    static int twice(int /*|*/n) {
        return n * 2;
    }

    public static void main(String[] args) {
        if (args.length > 100) {
            throw new AssertionError();
        }
    }
}
