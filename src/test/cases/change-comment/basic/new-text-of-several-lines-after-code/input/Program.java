public class Program {
    static int total(int count) {
        return count + 1; /*[*//* old *//*]*/
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
