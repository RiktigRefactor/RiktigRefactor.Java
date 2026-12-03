public class Program {
    public static void main(String[] args) {
        int total = 7 + 7 * 2;
        if (total != 21 || 7 + 1 != 8) {
            throw new AssertionError(total);
        }
    }
}
