public class Program {
    public static void main(String[] args) throws Exception {
        int count = 1;
        count = extracted(count);
        if (count != 2) {
            throw new AssertionError(count);
        }
    }

    private static int extracted(int count) {
        (count) += 1;
        return count;
    }
}
