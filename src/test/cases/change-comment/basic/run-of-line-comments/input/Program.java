public class Program {
    static int total(int count) {
        /*[*/// get the count
        // and add one/*]*/

        // add one
        return count + 1;
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
