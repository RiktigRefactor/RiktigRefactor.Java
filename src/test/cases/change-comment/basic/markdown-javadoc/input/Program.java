public class Program {
    /*[*//// Old,
    /// and *stale*./*]*/
    // An ordinary comment.
    static int total(int count) {
        return count + 1;
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
