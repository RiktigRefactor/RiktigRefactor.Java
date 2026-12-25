public class Program {
    static int next(int c) {
        c++;
        return c;
    }

    public static void main(String[] args) {
        int c = args.length + 3;
        int result = /*|*/next(c) + c;
        if (result != 7) {
            throw new AssertionError(result);
        }
    }
}
