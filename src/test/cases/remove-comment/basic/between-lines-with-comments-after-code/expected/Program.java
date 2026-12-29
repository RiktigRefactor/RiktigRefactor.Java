public class Program {
    static int total(int count) {
        count++; // a
        count++;
        count--; // c
        return count;
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
