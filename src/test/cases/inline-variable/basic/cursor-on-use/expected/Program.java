public class Program {
    public static void main(String[] args) {
        int first = 3 * 2;
        int second = 3 + 10;
        if (first != 6 || second != 13) {
            throw new AssertionError(second);
        }
    }
}
