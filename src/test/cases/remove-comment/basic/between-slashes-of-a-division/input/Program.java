public class Program {
    static int total(int count) {
        return 4 * count / /*[*//* a *//*]*//* b */count;
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
