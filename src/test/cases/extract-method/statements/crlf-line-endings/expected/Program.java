public class Program {
    public static void main(String[] args) {
        int count = 1;
        count = bump(count);
        if (count != 2) {
            throw new AssertionError(count);
        }
    }

    private static int bump(int count) {
        if (count > 0) {
            count = count + 1;
        }
        return count;
    }
}
