public class Program {
    public static void main(String[] args) {
        int /*|*/limit = 7;
        int total = limit + limit * 2;
        if (total != 21 || limit + 1 != 8) {
            throw new AssertionError(total);
        }
    }
}
