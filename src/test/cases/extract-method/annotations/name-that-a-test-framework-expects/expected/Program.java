public class Program {
    static int total(int count) {
        return testTotal(count) + 1;
    }

    private static int testTotal(int count) {
        return count * 2;
    }

    public static void main(String[] args) {
        if (total(2) != 5) {
            throw new AssertionError();
        }
    }
}
