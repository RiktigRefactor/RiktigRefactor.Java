public class Program {
    public static void main(String[] args) throws Exception {
        int count = 1;
        count = extracted(count);
        if (count != 2) {
            throw new AssertionError(count);
        }
    }

    private static int extracted(int count) {
        int previous = count++, current = count;
        return count;
    }
}
