public class Program {
    static int doubled(int c) {
        return c * 2;
    }

    public static void main(String[] args) {
        int c = args.length + 3;
        int result = /*|*/doubled(c) + c;
        c = 1;
        if (result != 9) {
            throw new AssertionError(result);
        }
    }
}
