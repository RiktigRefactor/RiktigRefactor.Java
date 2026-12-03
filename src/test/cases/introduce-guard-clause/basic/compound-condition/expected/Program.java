public class Program {
    static int count = 0;

    static void record(int a, int b) {
        if (!(a > 0 && b > 0 || a == b)) {
            return;
        }
        count++;
    }

    public static void main(String[] args) {
        record(1, 1);
        record(1, 0);
        record(0, 0);
        record(-1, 2);
        if (count != 2) {
            throw new AssertionError(count);
        }
    }
}
